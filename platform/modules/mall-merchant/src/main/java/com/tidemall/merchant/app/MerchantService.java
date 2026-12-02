package com.tidemall.merchant.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.common.core.PageResult;
import com.tidemall.identity.api.Role;
import com.tidemall.identity.api.UserApi;
import com.tidemall.merchant.api.MerchantApi;
import com.tidemall.merchant.api.MerchantErrorCode;
import com.tidemall.merchant.domain.Merchant;
import com.tidemall.merchant.domain.MerchantRepository;
import com.tidemall.merchant.domain.MerchantStaff;
import com.tidemall.merchant.domain.PayoutAddress;
import com.tidemall.merchant.domain.PayoutAddressChange;
import com.tidemall.merchant.domain.PayoutAddressChangeRepository;
import com.tidemall.merchant.domain.MerchantStaffRepository;
import com.tidemall.merchant.domain.MerchantStatus;
import com.tidemall.merchant.domain.MerchantType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
public class MerchantService implements MerchantApi {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9](?:[a-z0-9-]{1,62}[a-z0-9])$");
    private static final Pattern ADDRESS_PATTERN = Pattern.compile("^0x[0-9a-f]{40}$");
    private static final int MAX_PAGE_SIZE = 100;

    private final MerchantRepository merchants;
    private final MerchantStaffRepository staff;
    private final PayoutAddressChangeRepository payoutAddressChanges;
    private final UserApi userApi;

    public MerchantService(MerchantRepository merchants, MerchantStaffRepository staff,
                           PayoutAddressChangeRepository payoutAddressChanges, UserApi userApi) {
        this.merchants = merchants;
        this.staff = staff;
        this.payoutAddressChanges = payoutAddressChanges;
        this.userApi = userApi;
    }

    @Override
    @Transactional
    public MerchantView apply(UUID ownerUserId, ApplyCommand command) {
        if (command == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "request body is required");
        }
        userApi.get(ownerUserId);
        String name = requireText(command.name(), "name", 80);
        String slug = requireSlug(command.slug());
        String payoutAddress = requirePayoutAddress(command.payoutAddress());
        MerchantType type = parseType(command.type());
        Map<String, Object> kyc = command.kyc() == null ? Map.of() : command.kyc();

        Optional<Merchant> rejected = merchants.findFirstByOwnerUserIdAndStatus(ownerUserId, MerchantStatus.REJECTED);
        Optional<Merchant> current = merchants.findFirstByOwnerUserIdAndStatusNot(ownerUserId, MerchantStatus.REJECTED);
        if (current.isPresent()) {
            throw new BizException(MerchantErrorCode.MERCHANT_ALREADY_EXISTS,
                    "this user already owns a merchant account");
        }

        if (rejected.isPresent()) {
            UUID merchantId = rejected.get().getId();
            if (merchants.existsBySlugAndIdNot(slug, merchantId)) {
                throw new BizException(MerchantErrorCode.MERCHANT_SLUG_TAKEN, "merchant slug already exists");
            }
            if (merchants.existsByPayoutAddressAndIdNot(payoutAddress, merchantId)) {
                throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_TAKEN, "payout address already bound");
            }
        } else {
            if (merchants.existsBySlug(slug)) {
                throw new BizException(MerchantErrorCode.MERCHANT_SLUG_TAKEN, "merchant slug already exists");
            }
            if (merchants.existsByPayoutAddress(payoutAddress)) {
                throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_TAKEN, "payout address already bound");
            }
        }

        Merchant merchant = rejected
                .map(existing -> {
                    existing.reapply(name, slug, type, payoutAddress,
                            trimToNull(command.contactName()), trimToNull(command.contactPhone()), kyc);
                    return existing;
                })
                .orElseGet(() -> Merchant.apply(ownerUserId, name, slug, type, payoutAddress,
                        trimToNull(command.contactName()), trimToNull(command.contactPhone()), kyc));
        Merchant saved = merchants.save(merchant);
        if (staff.findByMerchantIdAndUserId(saved.getId(), ownerUserId).isEmpty()) {
            staff.save(MerchantStaff.owner(saved.getId(), ownerUserId));
        }
        return toView(saved);
    }

    @Override
    public MerchantView get(UUID merchantId) {
        return toView(requireMerchant(merchantId));
    }

    @Override
    public Optional<MerchantView> findByOwner(UUID ownerUserId) {
        return merchants.findFirstByOwnerUserIdOrderByCreatedAtDesc(ownerUserId)
                .map(MerchantService::toView);
    }

    @Override
    public PageResult<MerchantView> list(String status, int page, int size) {
        validatePaging(page, size);
        MerchantStatus filter = parseStatus(status);
        Page<Merchant> result = merchants.findAll(filter,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(MerchantService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    @Transactional
    public MerchantView approve(UUID merchantId, UUID reviewerId) {
        Merchant merchant = requireMerchant(merchantId);
        merchant.approve(reviewerId);
        userApi.grantRole(merchant.getOwnerUserId(), Role.MERCHANT_OWNER);
        return toView(merchant);
    }

    @Override
    @Transactional
    public MerchantView reject(UUID merchantId, UUID reviewerId, String reason) {
        String note = requireText(reason, "reason", 500);
        Merchant merchant = requireMerchant(merchantId);
        merchant.reject(reviewerId, note);
        return toView(merchant);
    }

    @Override
    @Transactional
    public MerchantView suspend(UUID merchantId, UUID reviewerId, String reason) {
        String note = requireText(reason, "reason", 500);
        Merchant merchant = requireMerchant(merchantId);
        merchant.suspend(reviewerId, note);
        userApi.revokeRole(merchant.getOwnerUserId(), Role.MERCHANT_OWNER);
        return toView(merchant);
    }

    @Override
    @Transactional
    public MerchantView resume(UUID merchantId, UUID reviewerId) {
        Merchant merchant = requireMerchant(merchantId);
        merchant.resume(reviewerId);
        userApi.grantRole(merchant.getOwnerUserId(), Role.MERCHANT_OWNER);
        return toView(merchant);
    }

    @Override
    @Transactional
    public MerchantView updateCommission(UUID merchantId, int commissionBps, UUID reviewerId) {
        if (commissionBps < 0 || commissionBps > 1000) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "commissionBps must be between 0 and 1000");
        }
        Merchant merchant = requireMerchant(merchantId);
        merchant.updateCommission(commissionBps);
        return toView(merchant);
    }

    @Override
    @Transactional
    public MerchantView updatePayoutAddress(UUID merchantId, String newAddress, UUID actorUserId) {
        if (actorUserId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "actorUserId is required");
        }
        Merchant merchant = requireMerchant(merchantId);
        if (!merchant.getOwnerUserId().equals(actorUserId)) {
            throw new BizException(MerchantErrorCode.MERCHANT_SCOPE_DENIED,
                    "only the merchant owner can change the payout address");
        }
        PayoutAddress next = PayoutAddress.of(newAddress);
        if (merchants.existsByPayoutAddressAndIdNot(next.value(), merchantId)) {
            throw new BizException(MerchantErrorCode.MERCHANT_PAYOUT_TAKEN,
                    "payout address is already bound to another merchant");
        }
        String previous = merchant.getPayoutAddress();
        merchant.changePayoutAddress(next.value());
        Merchant saved = merchants.save(merchant);
        payoutAddressChanges.save(PayoutAddressChange.record(merchantId, previous, next.value(), actorUserId));
        return toView(saved);
    }

    @Override
    public PageResult<PayoutAddressChangeView> payoutAddressChanges(UUID merchantId, int page, int size) {
        validatePaging(page, size);
        requireMerchant(merchantId);
        Page<PayoutAddressChange> result = payoutAddressChanges.findByMerchantId(merchantId,
                PageRequest.of(page - 1, size, Sort.by(Sort.Direction.DESC, "createdAt")));
        return new PageResult<>(result.getContent().stream().map(MerchantService::toChangeView).toList(),
                page, size, result.getTotalElements());
    }

    @Override
    public boolean isMember(UUID merchantId, UUID userId) {
        return staff.existsByMerchantIdAndUserIdAndStatus(merchantId, userId, MerchantStaff.STATUS_ACTIVE);
    }

    @Override
    public void requireMember(UUID merchantId, UUID userId) {
        if (!isMember(merchantId, userId)) {
            throw new BizException(MerchantErrorCode.MERCHANT_SCOPE_DENIED,
                    "current user does not belong to this merchant");
        }
    }

    @Override
    public void requireActive(UUID merchantId) {
        Merchant merchant = requireMerchant(merchantId);
        if (merchant.getStatus() != MerchantStatus.ACTIVE) {
            throw new BizException(MerchantErrorCode.MERCHANT_INACTIVE, "merchant is not active");
        }
    }

    private Merchant requireMerchant(UUID merchantId) {
        if (merchantId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "merchantId is required");
        }
        return merchants.findById(merchantId)
                .orElseThrow(() -> new BizException(MerchantErrorCode.MERCHANT_NOT_FOUND, "merchant not found"));
    }

    private static MerchantView toView(Merchant merchant) {
        return new MerchantView(
                merchant.getId(),
                merchant.getOwnerUserId(),
                merchant.getName(),
                merchant.getSlug(),
                merchant.getType().name(),
                merchant.getStatus().name(),
                merchant.getCommissionBps(),
                merchant.getPayoutAddress(),
                merchant.getContactName(),
                merchant.getContactPhone(),
                merchant.getReviewNote(),
                merchant.getCreatedAt(),
                merchant.getUpdatedAt());
    }

    private static PayoutAddressChangeView toChangeView(PayoutAddressChange change) {
        return new PayoutAddressChangeView(
                change.getId(),
                change.getMerchantId(),
                change.getOldAddress(),
                change.getNewAddress(),
                change.getChangedBy(),
                change.getCreatedAt());
    }

    private static MerchantType parseType(String type) {
        if (type == null || type.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "type is required");
        }
        try {
            return MerchantType.valueOf(type.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported merchant type");
        }
    }

    private static MerchantStatus parseStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return MerchantStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "unsupported merchant status");
        }
    }

    private static String requireSlug(String value) {
        String slug = requireText(value, "slug", 64).toLowerCase(Locale.ROOT);
        if (!SLUG_PATTERN.matcher(slug).matches()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "slug must be 3-64 chars of lowercase letters, digits or hyphens");
        }
        return slug;
    }

    private static String requirePayoutAddress(String value) {
        String address = requireText(value, "payoutAddress", 42).toLowerCase(Locale.ROOT);
        if (!ADDRESS_PATTERN.matcher(address).matches()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "invalid payout wallet address");
        }
        return address;
    }

    private static String requireText(String value, String field, int maxLength) {
        if (value == null || value.isBlank()) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, field + " is too long");
        }
        return trimmed;
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static void validatePaging(int page, int size) {
        if (page < 1 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "page must be >= 1 and size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
