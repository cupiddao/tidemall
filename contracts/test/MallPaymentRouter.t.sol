// SPDX-License-Identifier: MIT
pragma solidity 0.8.24;

import {Test} from "forge-std/Test.sol";
import {IERC20} from "@openzeppelin/contracts/token/ERC20/IERC20.sol";
import {MallPaymentRouter} from "../src/MallPaymentRouter.sol";
import {MockUSDT} from "../src/mock/MockUSDT.sol";

contract MallPaymentRouterTest is Test {
    MockUSDT internal usdt;
    MallPaymentRouter internal router;

    address internal treasury = makeAddr("treasury");
    address internal merchant = makeAddr("merchant");
    address internal buyer = makeAddr("buyer");
    address internal relayer = makeAddr("relayer");

    uint16 internal constant FEE_BPS = 500;
    uint64 internal constant RELEASE_DELAY = 7 days;
    uint256 internal constant PRICE = 100e18;
    bytes32 internal constant ORDER_KEY = keccak256("TM202611030001|salt");

    function setUp() public {
        usdt = new MockUSDT();
        router = new MallPaymentRouter(IERC20(address(usdt)), treasury, FEE_BPS, RELEASE_DELAY);
        router.grantRole(router.RELAYER_ROLE(), relayer);
        usdt.mint(buyer, 1_000e18);
    }

    function _pay(uint256 amount) internal {
        vm.startPrank(buyer);
        usdt.approve(address(router), amount);
        router.payOrder(ORDER_KEY, merchant, amount, block.timestamp + 15 minutes);
        vm.stopPrank();
    }

    function test_paySplitsFeeAndHoldsMerchantShare() public {
        _pay(PRICE);
        uint256 fee = (PRICE * FEE_BPS) / 10_000;
        assertEq(usdt.balanceOf(address(router)), PRICE);
        assertEq(router.pendingOf(merchant), PRICE - fee);
        assertEq(router.pendingFees(), fee);
        assertEq(usdt.balanceOf(treasury), 0, "fee leaves only on release");
        assertEq(usdt.balanceOf(buyer), 900e18);
    }

    function test_revertOnDuplicatePayment() public {
        _pay(PRICE);
        vm.startPrank(buyer);
        usdt.approve(address(router), PRICE);
        vm.expectRevert(MallPaymentRouter.AlreadyPaid.selector);
        router.payOrder(ORDER_KEY, merchant, PRICE, block.timestamp + 15 minutes);
        vm.stopPrank();
    }

    function test_revertWhenExpired() public {
        vm.startPrank(buyer);
        usdt.approve(address(router), PRICE);
        vm.expectRevert(MallPaymentRouter.PaymentExpired.selector);
        router.payOrder(ORDER_KEY, merchant, PRICE, block.timestamp - 1);
        vm.stopPrank();
    }

    function test_releaseAfterDelayThenWithdraw() public {
        _pay(PRICE);
        vm.warp(block.timestamp + RELEASE_DELAY);
        router.release(ORDER_KEY);

        uint256 fee = (PRICE * FEE_BPS) / 10_000;
        assertEq(router.withdrawableOf(merchant), PRICE - fee);
        assertEq(usdt.balanceOf(treasury), fee);

        vm.prank(merchant);
        router.withdraw(address(0));
        assertEq(usdt.balanceOf(merchant), PRICE - fee);
        assertEq(router.withdrawableOf(merchant), 0);
    }

    function test_relayerCanReleaseEarly() public {
        _pay(PRICE);
        vm.prank(relayer);
        router.release(ORDER_KEY);
        assertGt(router.withdrawableOf(merchant), 0);
    }

    function test_revertReleaseBeforeDelayForNonRelayer() public {
        _pay(PRICE);
        // the deployer is granted RELAYER_ROLE in the constructor, so use an unrelated caller
        vm.prank(address(0xBEEF));
        vm.expectRevert(MallPaymentRouter.NotYetReleasable.selector);
        router.release(ORDER_KEY);
    }

    function test_refundBeforeReleaseReturnsFullAmount() public {
        _pay(PRICE);
        uint256 before = usdt.balanceOf(buyer);
        router.refund(ORDER_KEY);
        assertEq(usdt.balanceOf(buyer), before + PRICE);
        assertEq(router.pendingOf(merchant), 0);
        assertEq(router.pendingFees(), 0);
    }

    function test_revertRefundAfterRelease() public {
        _pay(PRICE);
        vm.warp(block.timestamp + RELEASE_DELAY);
        router.release(ORDER_KEY);
        vm.expectRevert(MallPaymentRouter.AlreadyReleased.selector);
        router.refund(ORDER_KEY);
    }

    function test_revertRefundWithoutRole() public {
        _pay(PRICE);
        vm.prank(buyer);
        vm.expectRevert();
        router.refund(ORDER_KEY);
    }

    function test_pauseBlocksPayment() public {
        router.pause();
        vm.startPrank(buyer);
        usdt.approve(address(router), PRICE);
        vm.expectRevert();
        router.payOrder(ORDER_KEY, merchant, PRICE, block.timestamp + 15 minutes);
        vm.stopPrank();
    }

    function test_merchantFeeOverridesDefaultRate() public {
        router.setMerchantFeeBps(merchant, 800);
        assertEq(router.merchantFeeBpsOf(merchant), 800);
        assertTrue(router.merchantFeeConfigured(merchant));

        _pay(PRICE);
        uint256 fee = (PRICE * 800) / 10_000;
        assertEq(router.pendingOf(merchant), PRICE - fee);
        assertEq(router.pendingFees(), fee);
    }

    function test_clearMerchantFeeRestoresDefaultRate() public {
        router.setMerchantFeeBps(merchant, 800);
        router.clearMerchantFeeBps(merchant);
        assertEq(router.merchantFeeBpsOf(merchant), FEE_BPS);
        assertFalse(router.merchantFeeConfigured(merchant));
    }

    function test_merchantFeeChangeOnlyAffectsFuturePayments() public {
        _pay(PRICE);
        uint256 originalFee = (PRICE * FEE_BPS) / 10_000;
        router.setMerchantFeeBps(merchant, 900);
        assertEq(router.pendingOf(merchant), PRICE - originalFee);
        assertEq(router.pendingFees(), originalFee);
    }

    function test_revertMerchantFeeAboveMax() public {
        vm.expectRevert(MallPaymentRouter.FeeTooHigh.selector);
        router.setMerchantFeeBps(merchant, 1_001);
    }

    function test_revertMerchantFeeWithoutRole() public {
        vm.prank(buyer);
        vm.expectRevert();
        router.setMerchantFeeBps(merchant, 800);
    }

    function testFuzz_payAndRelease(uint96 amount) public {
        amount = uint96(bound(amount, 1, 1_000e18));
        _pay(amount);
        uint256 fee = (uint256(amount) * FEE_BPS) / 10_000;
        assertEq(router.pendingOf(merchant), uint256(amount) - fee);

        vm.warp(block.timestamp + RELEASE_DELAY);
        router.release(ORDER_KEY);
        assertEq(router.withdrawableOf(merchant), uint256(amount) - fee);
    }
}
