// SPDX-License-Identifier: MIT
pragma solidity 0.8.24;

import {AccessControl} from "@openzeppelin/contracts/access/AccessControl.sol";
import {IERC20} from "@openzeppelin/contracts/token/ERC20/IERC20.sol";
import {SafeERC20} from "@openzeppelin/contracts/token/ERC20/utils/SafeERC20.sol";
import {Pausable} from "@openzeppelin/contracts/utils/Pausable.sol";
import {ReentrancyGuard} from "@openzeppelin/contracts/utils/ReentrancyGuard.sol";

/**
 * @title MallPaymentRouter
 * @notice Receives USDT (BEP-20) payments for TideMall orders and holds the merchant share
 *         in escrow until the dispute window has passed (or a relayer releases it early).
 *
 * Flow:
 *   payOrder  -> funds held by this contract, fee accounted separately
 *   release   -> merchant share becomes withdrawable (after releaseDelay or by RELAYER_ROLE)
 *   withdraw  -> merchant transfers its withdrawable balance out
 *   refund    -> full refund to the payer, allowed only before release (REFUND_ROLE)
 *
 * Amounts are in the token's smallest unit. The backend converts 6-decimal business amounts
 * with `Money.toChainAmount(token.decimals())`.
 */
contract MallPaymentRouter is AccessControl, ReentrancyGuard, Pausable {
    using SafeERC20 for IERC20;

    bytes32 public constant REFUND_ROLE = keccak256("REFUND_ROLE");
    bytes32 public constant RELAYER_ROLE = keccak256("RELAYER_ROLE");

    uint16 public constant MAX_FEE_BPS = 1_000; // 10%
    uint64 public constant MAX_RELEASE_DELAY = 30 days;

    struct Payment {
        address payer;
        address merchant;
        uint256 amount;
        uint256 fee;
        uint64 paidAt;
        bool released;
        bool refunded;
    }

    IERC20 public immutable usdt;
    address public treasury;
    uint16 public feeBps;
    uint64 public releaseDelay;

    mapping(bytes32 orderKey => Payment) private _payments;
    mapping(address merchant => uint256) private _pending;
    mapping(address merchant => uint256) private _withdrawable;
    mapping(address merchant => uint16) private _merchantFeeBps;
    mapping(address merchant => bool) private _merchantFeeConfigured;
    uint256 private _pendingFees;

    event OrderPaid(
        bytes32 indexed orderKey,
        address indexed payer,
        address indexed merchant,
        uint256 amount,
        uint256 fee
    );
    event Released(bytes32 indexed orderKey, address indexed merchant, uint256 amount);
    event OrderRefunded(bytes32 indexed orderKey, address indexed payer, uint256 amount);
    event Withdrawn(address indexed merchant, address indexed to, uint256 amount);
    event FeeUpdated(uint16 feeBps);
    event MerchantFeeUpdated(address indexed merchant, uint16 feeBps);
    event MerchantFeeCleared(address indexed merchant);
    event ReleaseDelayUpdated(uint64 releaseDelay);
    event TreasuryUpdated(address treasury);

    error ZeroAddress();
    error InvalidAmount();
    error PaymentExpired();
    error AlreadyPaid();
    error UnknownOrder();
    error AlreadyReleased();
    error AlreadyRefunded();
    error FeeTooHigh();
    error DelayTooLong();
    error NotYetReleasable();
    error NothingToWithdraw();

    constructor(IERC20 usdt_, address treasury_, uint16 feeBps_, uint64 releaseDelay_) {
        if (address(usdt_) == address(0) || treasury_ == address(0)) revert ZeroAddress();
        if (feeBps_ > MAX_FEE_BPS) revert FeeTooHigh();
        if (releaseDelay_ > MAX_RELEASE_DELAY) revert DelayTooLong();

        usdt = usdt_;
        treasury = treasury_;
        feeBps = feeBps_;
        releaseDelay = releaseDelay_;

        _grantRole(DEFAULT_ADMIN_ROLE, msg.sender);
        _grantRole(REFUND_ROLE, msg.sender);
        _grantRole(RELAYER_ROLE, msg.sender);
    }

    // ---------------------------------------------------------------------
    // Payments
    // ---------------------------------------------------------------------

    function payOrder(bytes32 orderKey, address merchant, uint256 amount, uint256 deadline)
        external
        nonReentrant
        whenNotPaused
    {
        if (orderKey == bytes32(0) || merchant == address(0)) revert ZeroAddress();
        if (amount == 0) revert InvalidAmount();
        if (deadline < block.timestamp) revert PaymentExpired();

        Payment storage payment = _payments[orderKey];
        if (payment.paidAt != 0) revert AlreadyPaid();

        uint256 fee = (amount * effectiveFeeBps(merchant)) / 10_000;
        uint256 merchantAmount = amount - fee;

        payment.payer = msg.sender;
        payment.merchant = merchant;
        payment.amount = amount;
        payment.fee = fee;
        payment.paidAt = uint64(block.timestamp);

        _pending[merchant] += merchantAmount;
        _pendingFees += fee;

        usdt.safeTransferFrom(msg.sender, address(this), amount);

        emit OrderPaid(orderKey, msg.sender, merchant, amount, fee);
    }

    /// @notice Makes the merchant share withdrawable. Anyone may call after the release delay.
    function release(bytes32 orderKey) external nonReentrant {
        Payment storage payment = _payments[orderKey];
        if (payment.paidAt == 0) revert UnknownOrder();
        if (payment.released) revert AlreadyReleased();
        if (payment.refunded) revert AlreadyRefunded();
        if (block.timestamp < payment.paidAt + releaseDelay && !hasRole(RELAYER_ROLE, msg.sender)) {
            revert NotYetReleasable();
        }

        payment.released = true;
        uint256 merchantAmount = payment.amount - payment.fee;
        _pending[payment.merchant] -= merchantAmount;
        _withdrawable[payment.merchant] += merchantAmount;

        uint256 fee = payment.fee;
        if (fee > 0) {
            _pendingFees -= fee;
            usdt.safeTransfer(treasury, fee);
        }

        emit Released(orderKey, payment.merchant, merchantAmount);
    }

    /// @notice Full refund to the payer. Only possible before the merchant share is released.
    function refund(bytes32 orderKey) external nonReentrant onlyRole(REFUND_ROLE) {
        Payment storage payment = _payments[orderKey];
        if (payment.paidAt == 0) revert UnknownOrder();
        if (payment.released) revert AlreadyReleased();
        if (payment.refunded) revert AlreadyRefunded();

        payment.refunded = true;
        uint256 merchantAmount = payment.amount - payment.fee;
        _pending[payment.merchant] -= merchantAmount;
        _pendingFees -= payment.fee;

        usdt.safeTransfer(payment.payer, payment.amount);

        emit OrderRefunded(orderKey, payment.payer, payment.amount);
    }

    function withdraw(address to) external nonReentrant {
        uint256 amount = _withdrawable[msg.sender];
        if (amount == 0) revert NothingToWithdraw();
        _withdrawable[msg.sender] = 0;
        address recipient = to == address(0) ? msg.sender : to;
        usdt.safeTransfer(recipient, amount);
        emit Withdrawn(msg.sender, recipient, amount);
    }

    // ---------------------------------------------------------------------
    // Views
    // ---------------------------------------------------------------------

    function paymentOf(bytes32 orderKey) external view returns (Payment memory) {
        return _payments[orderKey];
    }

    function pendingOf(address merchant) external view returns (uint256) {
        return _pending[merchant];
    }

    function withdrawableOf(address merchant) external view returns (uint256) {
        return _withdrawable[merchant];
    }

    function pendingFees() external view returns (uint256) {
        return _pendingFees;
    }

    function merchantFeeBpsOf(address merchant) public view returns (uint16) {
        return _merchantFeeConfigured[merchant] ? _merchantFeeBps[merchant] : feeBps;
    }

    function merchantFeeConfigured(address merchant) external view returns (bool) {
        return _merchantFeeConfigured[merchant];
    }

    function effectiveFeeBps(address merchant) public view returns (uint16) {
        return _merchantFeeConfigured[merchant] ? _merchantFeeBps[merchant] : feeBps;
    }

    // ---------------------------------------------------------------------
    // Admin
    // ---------------------------------------------------------------------

    function setFeeBps(uint16 newFeeBps) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (newFeeBps > MAX_FEE_BPS) revert FeeTooHigh();
        feeBps = newFeeBps;
        emit FeeUpdated(newFeeBps);
    }

    function setMerchantFeeBps(address merchant, uint16 newFeeBps) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (merchant == address(0)) revert ZeroAddress();
        if (newFeeBps > MAX_FEE_BPS) revert FeeTooHigh();
        _merchantFeeBps[merchant] = newFeeBps;
        _merchantFeeConfigured[merchant] = true;
        emit MerchantFeeUpdated(merchant, newFeeBps);
    }

    function clearMerchantFeeBps(address merchant) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (merchant == address(0)) revert ZeroAddress();
        delete _merchantFeeBps[merchant];
        delete _merchantFeeConfigured[merchant];
        emit MerchantFeeCleared(merchant);
    }

    function setReleaseDelay(uint64 newDelay) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (newDelay > MAX_RELEASE_DELAY) revert DelayTooLong();
        releaseDelay = newDelay;
        emit ReleaseDelayUpdated(newDelay);
    }

    function setTreasury(address newTreasury) external onlyRole(DEFAULT_ADMIN_ROLE) {
        if (newTreasury == address(0)) revert ZeroAddress();
        treasury = newTreasury;
        emit TreasuryUpdated(newTreasury);
    }

    function pause() external onlyRole(DEFAULT_ADMIN_ROLE) {
        _pause();
    }

    function unpause() external onlyRole(DEFAULT_ADMIN_ROLE) {
        _unpause();
    }
}
