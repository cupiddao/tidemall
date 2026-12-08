package com.tidemall.points.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.PageResult;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.identity.api.AuthApi;
import com.tidemall.identity.api.PaymentPasswordApi;
import com.tidemall.identity.api.ReferralApi;
import com.tidemall.identity.api.UserApi;
import com.tidemall.points.api.PointsAdminApi;
import com.tidemall.points.api.PointsApi;
import com.tidemall.points.api.PointsErrorCode;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.GrantSearchRepository;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsCatalogRedemption;
import com.tidemall.points.domain.PointsCatalogRedemptionRepository;
import com.tidemall.points.domain.PointsProduct;
import com.tidemall.points.domain.PointsProductRepository;
import com.tidemall.points.domain.PointsProductStatus;
import com.tidemall.points.domain.PointsRedemption;
import com.tidemall.points.domain.PointsRedemptionRepository;
import com.tidemall.points.domain.PointsRedemptionSearchRepository;
import com.tidemall.points.domain.RedemptionQuery;
import com.tidemall.points.domain.PointsRedemptionStatus;
import com.tidemall.points.domain.PointsYieldPosition;
import com.tidemall.points.domain.PointsYieldPositionRepository;
import com.tidemall.points.domain.YieldSearchRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PointsService implements PointsApi, PointsAdminApi {

    private static final int MAX_REDEMPTION_QUANTITY = 1_000_000;
    private static final int MAX_COVER_BYTES = 200 * 1024;
    private static final java.util.regex.Pattern COVER_DATA_URL =
            java.util.regex.Pattern.compile("^data:(image/(?:png|jpeg|webp|gif));base64,([A-Za-z0-9+/=\\r\\n]+)$");

    private final PointsAccountRepository accounts;
    private final PointsLedgerRepository ledgers;
    private final PointsProductRepository products;
    private final PointsRedemptionRepository redemptions;
    private final PointsRedemptionSearchRepository redemptionSearch;
    private final GrantSearchRepository grantSearch;
    private final PointsYieldPositionRepository yieldPositions;
    private final PointsCatalogRedemptionRepository catalogRedemptions;
    private final YieldSearchRepository yieldSearchRepository;
    private final UserApi userApi;
    private final PaymentPasswordApi paymentPasswordApi;
    private final ReferralApi referralApi;
    private final PointsYieldProperties yieldProperties;

    public PointsService(PointsAccountRepository accounts, PointsLedgerRepository ledgers,
                         PointsProductRepository products, PointsRedemptionRepository redemptions,
                         PointsRedemptionSearchRepository redemptionSearch, GrantSearchRepository grantSearch,
                         PointsYieldPositionRepository yieldPositions, PointsCatalogRedemptionRepository catalogRedemptions, YieldSearchRepository yieldSearchRepository, UserApi userApi,
                         PaymentPasswordApi paymentPasswordApi, ReferralApi referralApi, PointsYieldProperties yieldProperties) {
        this.accounts = accounts;
        this.ledgers = ledgers;
        this.products = products;
        this.redemptions = redemptions;
        this.redemptionSearch = redemptionSearch;
        this.grantSearch = grantSearch;
        this.yieldPositions = yieldPositions;
        this.catalogRedemptions = catalogRedemptions;
        this.yieldSearchRepository = yieldSearchRepository;
        this.userApi = userApi;
        this.paymentPasswordApi = paymentPasswordApi;
        this.referralApi = referralApi;
        this.yieldProperties = yieldProperties;
    }

    @Override
    @Transactional(readOnly = true)
    public AccountView account(UUID userId) {
        requireUser(userId);
        return accounts.findById(userId)
                .map(account -> new AccountView(account.getUserId(), account.getBalance(),
                        account.getEarnedTotal(), account.getSpentTotal()))
                .orElseGet(() -> new AccountView(userId, 0, 0, 0));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductView> products(UUID userIdOrNull) {
        return products.findByStatusAndDeletedAtIsNullOrderBySortAsc(PointsProductStatus.ACTIVE).stream()
                .map(product -> toProductView(product, userIdOrNull))
                .toList();
    }

    @Override
    @Transactional
    public RedemptionView redeem(UUID userId, UUID productId, int quantity, String paymentPassword) {
        requireUser(userId);
        if (productId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "缺少商品参数");
        }
        if (quantity < 1 || quantity > MAX_REDEMPTION_QUANTITY) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                    "兑换数量需在 1-" + MAX_REDEMPTION_QUANTITY + " 之间");
        }
        // 积分属于资产型余额，消费前必须二次确认支付密码（未设置/锁定/错误会直接抛出）
        paymentPasswordApi.verify(userId, paymentPassword);
        PointsProduct product = products.findByIdForUpdate(productId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_PRODUCT_NOT_FOUND,
                        "积分商品不存在"));
        if (!product.isActive()) {
            throw new BizException(PointsErrorCode.POINTS_PRODUCT_INACTIVE, "积分商品已下架");
        }
        int remainingStock = product.getStock() - product.getExchanged();
        if (remainingStock < quantity) {
            throw new BizException(PointsErrorCode.POINTS_PRODUCT_SOLD_OUT,
                    "库存不足，仅剩 " + Math.max(remainingStock, 0) + " 份");
        }
        long redeemedQuantity = redemptions.sumQuantityByUserIdAndProductId(userId, productId);
        if (redeemedQuantity + quantity > product.getPerUserLimit()) {
            throw new BizException(PointsErrorCode.POINTS_LIMIT_REACHED,
                    "每人限兑 " + product.getPerUserLimit() + " 份，您已兑换 " + redeemedQuantity + " 份");
        }
        long cost = Math.multiplyExact(product.getPointsPrice(), quantity);
        PointsAccount account = accounts.findByIdForUpdate(userId).orElse(null);
        if (account == null || account.getBalance() < cost) {
            throw new BizException(PointsErrorCode.POINTS_INSUFFICIENT, "积分不足");
        }
        account.debit(cost);
        product.exchange(quantity);
        accounts.save(account);
        products.save(product);
        PointsRedemption redemption = redemptions.save(
                PointsRedemption.complete(userId, product, quantity));
        ledgers.save(PointsLedger.redeem(userId, cost, account.getBalance(),
                redemption.getId(), "兑换 " + product.getTitle() + " ×" + quantity));
        // 兑换即创建积分产出仓位：每 10 天产出一次，共 18 期（180 天）
        yieldPositions.save(PointsYieldPosition.start(userId, redemption.getId(),
                product.getTitle(), cost, Instant.now(), yieldProperties.getPeriod(),
                yieldProperties.getTotalPeriods()));
        return toRedemptionView(redemption);
    }

    @Override
    @Transactional(readOnly = true)
    public TeamRedemptionsView teamRedemptions(UUID userId, int page, int size) {
        requireUser(userId);
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<UUID> members = referralApi.teamMemberIds(userId);
        if (members == null || members.isEmpty()) {
            return new TeamRedemptionsView(0, List.of(), safePage, safeSize, 0);
        }
        Page<PointsRedemption> found = redemptionSearch.search(
                RedemptionQuery.of(null, null, null, null, members),
                PageRequest.of(safePage - 1, safeSize));
        List<UUID> rowUserIds = found.getContent().stream().map(PointsRedemption::getUserId).distinct().toList();
        Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(rowUserIds);
        Map<UUID, String> loginNames = userApi.findLoginNames(rowUserIds);
        List<TeamRedemptionView> items = found.getContent().stream()
                .map(redemption -> {
                    AuthApi.UserView member = usersById.get(redemption.getUserId());
                    return new TeamRedemptionView(redemption.getId(), RedemptionNumbers.of(redemption.getId()),
                            redemption.getUserId(), member == null ? null : member.userNo(),
                            member == null ? null : member.wallet(),
                            loginNames.get(redemption.getUserId()),
                            member == null ? null : member.nickname(),
                            redemption.getProductTitle(), redemption.getPointsCost(),
                            redemption.getQuantity(), redemption.getStatus().name(), redemption.getCreatedAt());
                })
                .toList();
        return new TeamRedemptionsView(members.size(), items, safePage, safeSize, found.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public TeamCatalogRedemptionsView teamCatalogRedemptions(UUID userId) {
        requireUser(userId);
        List<UUID> members = referralApi.teamMemberIds(userId);
        if (members == null || members.isEmpty()) {
            return new TeamCatalogRedemptionsView(0, List.of());
        }
        List<PointsCatalogRedemption> found = catalogRedemptions
                .findTop50ByUserIdInOrderByCreatedAtDesc(members);
        if (found.isEmpty()) {
            return new TeamCatalogRedemptionsView(members.size(), List.of());
        }
        List<UUID> rowUserIds = found.stream().map(PointsCatalogRedemption::getUserId).distinct().toList();
        Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(rowUserIds);
        Map<UUID, String> loginNames = userApi.findLoginNames(rowUserIds);
        List<TeamCatalogRedemptionView> items = found.stream().map(item -> {
            AuthApi.UserView user = usersById.get(item.getUserId());
            return new TeamCatalogRedemptionView(item.getId(), RedemptionNumbers.of(item.getId()),
                    item.getUserId(), user == null ? null : user.userNo(),
                    user == null ? null : user.wallet(), loginNames.get(item.getUserId()),
                    user == null ? null : user.nickname(), item.getSpuTitle(), item.getSkuTitle(),
                    item.getQuantity(), item.getCreatedAt());
        }).toList();
        return new TeamCatalogRedemptionsView(members.size(), items);
    }

    @Override
    @Transactional(readOnly = true)
    public List<RedemptionView> myRedemptions(UUID userId) {
        requireUser(userId);
        return redemptions.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(PointsService::toRedemptionView)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProductView> listProducts() {
        return products.findAllByDeletedAtIsNullOrderByCreatedAtDesc().stream()
                .map(product -> toProductView(product, null))
                .toList();
    }

    @Override
    @Transactional
    public ProductView createProduct(CreateProductCommand command) {
        PointsProduct product = PointsProduct.create(command.title().trim(),
                command.subtitle() == null ? null : command.subtitle().trim(),
                resolveCoverUrl(command.coverUrl(), null),
                command.pointsPrice(),
                command.stock(),
                command.perUserLimit() == null ? 1 : command.perUserLimit(),
                command.sort() == null ? 0 : command.sort());
        return toProductView(products.save(product), null);
    }

    @Override
    @Transactional
    public ProductView changeProductStatus(UUID productId, ChangeStatusCommand command) {
        // 与兑换同一把行锁：否则 Hibernate 的全列 UPDATE 会把并发兑换写入的 exchanged 覆盖回旧值（超兑）
        PointsProduct product = products.findByIdForUpdate(productId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_PRODUCT_NOT_FOUND,
                        "积分商品不存在"));
        product.changeStatus(parseStatus(command.status()));
        return toProductView(products.save(product), null);
    }

    @Override
    @Transactional
    public ProductView updateProduct(UUID productId, UpdateProductCommand command) {
        PointsProduct product = products.findByIdForUpdate(productId)
                .filter(candidate -> !candidate.isDeleted())
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_PRODUCT_NOT_FOUND,
                        "积分商品不存在"));
        try {
            product.update(command.title().trim(),
                    command.subtitle() == null ? null : command.subtitle().trim(),
                    resolveCoverUrl(command.coverUrl(), product.getCoverUrl()),
                    command.pointsPrice(),
                    command.stock(),
                    command.perUserLimit() == null ? product.getPerUserLimit() : command.perUserLimit(),
                    command.sort() == null ? product.getSort() : command.sort());
        } catch (IllegalStateException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "库存不能低于已兑换 " + product.getExchanged() + " 份");
        }
        return toProductView(products.save(product), null);
    }

    @Override
    @Transactional
    public void deleteProduct(UUID productId) {
        PointsProduct product = products.findByIdForUpdate(productId)
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_PRODUCT_NOT_FOUND,
                        "积分商品不存在"));
        if (product.isDeleted()) {
            return;
        }
        product.softDelete(Instant.now());
        products.save(product);
    }

    @Override
    @Transactional(readOnly = true)
    public PointsAdminView account(String identifier) {
        AuthApi.UserView user = requireUserByIdentifier(identifier);
        return accounts.findById(user.id())
                .map(account -> toAdminView(account, user))
                .orElseGet(() -> new PointsAdminView(user.id(), user.userNo(), user.wallet(), user.nickname(), 0, 0, 0));
    }

    @Override
    @Transactional
    public PointsAdminView grant(GrantCommand command) {
        AuthApi.UserView user = requireUserByIdentifier(command.identifier());
        // 行不存在时 SELECT ... FOR UPDATE 不会加锁，两个并发首发会互相覆盖；
        // 先幂等插入占位行，再按行锁读取。
        accounts.ensureExists(user.id());
        PointsAccount account = accounts.findByIdForUpdate(user.id())
                .orElseGet(() -> PointsAccount.open(user.id()));
        account.credit(command.points());
        accounts.save(account);
        String remark = command.remark() == null || command.remark().isBlank()
                ? "平台发放积分"
                : command.remark().trim();
        ledgers.save(PointsLedger.grant(user.id(), command.points(), account.getBalance(), remark));
        return toAdminView(account, user);
    }

    @Override
    @Transactional(readOnly = true)
    public List<LedgerView> ledger(UUID userId) {
        requireUser(userId);
        return ledgers.findTop50ByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(PointsService::toLedgerView)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminRedemptionView> searchRedemptions(String keyword, String teamOf, UUID productId,
                                                             String status, Instant createdFrom,
                                                             Instant createdTo, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        PointsRedemptionStatus statusFilter = parseRedemptionStatus(status);
        List<UUID> userIds = null;
        if (teamOf != null && !teamOf.isBlank()) {
            AuthApi.UserView owner = findUserByIdentifier(teamOf)
                    .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_USER_NOT_FOUND,
                            "未找到团队所属用户：" + teamOf.trim()));
            List<UUID> members = referralApi.teamMemberIds(owner.id());
            if (members == null || members.isEmpty()) {
                return new PageResult<>(List.of(), safePage, safeSize, 0);
            }
            userIds = members;
        }
        if (keyword != null && !keyword.isBlank()) {
            List<AuthApi.UserView> matches = searchUsers(keyword);
            if (matches.isEmpty()) {
                return new PageResult<>(List.of(), safePage, safeSize, 0);
            }
            List<UUID> keywordIds = matches.stream().map(AuthApi.UserView::id).toList();
            if (userIds == null) {
                userIds = keywordIds;
            } else {
                java.util.Set<UUID> allowed = new java.util.HashSet<>(userIds);
                userIds = keywordIds.stream().filter(allowed::contains).toList();
                if (userIds.isEmpty()) {
                    return new PageResult<>(List.of(), safePage, safeSize, 0);
                }
            }
        }
        boolean filterUsers = userIds != null;
        Page<PointsRedemption> found = redemptionSearch.search(
                RedemptionQuery.of(productId, statusFilter, createdFrom, createdTo,
                        filterUsers ? userIds : null),
                PageRequest.of(safePage - 1, safeSize));
        List<UUID> rowUserIds = found.getContent().stream().map(PointsRedemption::getUserId).distinct().toList();
        Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(rowUserIds);
        Map<UUID, String> loginNames = userApi.findLoginNames(rowUserIds);
        List<AdminRedemptionView> items = found.getContent().stream()
                .map(redemption -> {
                    AuthApi.UserView user = usersById.get(redemption.getUserId());
                    return new AdminRedemptionView(redemption.getId(), RedemptionNumbers.of(redemption.getId()),
                            redemption.getUserId(), user == null ? null : user.userNo(),
                            user == null ? null : user.wallet(),
                            loginNames.get(redemption.getUserId()),
                            user == null ? null : user.nickname(),
                            redemption.getProductId(), redemption.getProductTitle(),
                            redemption.getPointsCost(), redemption.getQuantity(),
                            redemption.getStatus().name(), redemption.getCreatedAt());
                })
                .toList();
        return new PageResult<>(items, safePage, safeSize, found.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminGrantView> searchGrants(String keyword, Instant createdFrom, Instant createdTo,
                                                   int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<UUID> userIds = null;
        if (keyword != null && !keyword.isBlank()) {
            List<AuthApi.UserView> matches = searchUsers(keyword);
            if (matches.isEmpty()) {
                return new PageResult<>(List.of(), safePage, safeSize, 0);
            }
            userIds = matches.stream().map(AuthApi.UserView::id).toList();
        }
        Page<PointsLedger> found = grantSearch.search(userIds, createdFrom, createdTo,
                PageRequest.of(safePage - 1, safeSize));
        List<UUID> rowUserIds = found.getContent().stream().map(PointsLedger::getUserId).distinct().toList();
        Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(rowUserIds);
        Map<UUID, String> loginNames = userApi.findLoginNames(rowUserIds);
        List<AdminGrantView> items = found.getContent().stream()
                .map(ledger -> {
                    AuthApi.UserView user = usersById.get(ledger.getUserId());
                    return new AdminGrantView(ledger.getId(), ledger.getUserId(),
                            user == null ? null : user.userNo(), user == null ? null : user.wallet(), loginNames.get(ledger.getUserId()),
                            user == null ? null : user.nickname(), ledger.getDelta(),
                            ledger.getBalanceAfter(), ledger.getRemark(), ledger.getCreatedAt());
                })
                .toList();
        return new PageResult<>(items, safePage, safeSize, found.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public TeamMembersView teamMembers(String identifier, int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        AuthApi.UserView owner = requireUserByIdentifier(identifier);
        java.util.Map<UUID, String> ownerLogin = userApi.findLoginNames(List.of(owner.id()));
        TeamMemberView ownerView = new TeamMemberView(owner.id(), owner.userNo(), owner.wallet(),
                ownerLogin.get(owner.id()), owner.nickname(), owner.roles());
        List<UUID> members = referralApi.teamMemberIds(owner.id());
        if (members == null || members.isEmpty()) {
            return new TeamMembersView(ownerView, 0, safePage, safeSize, List.of());
        }
        java.util.Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(members);
        java.util.Map<UUID, String> loginNames = userApi.findLoginNames(members);
        List<TeamMemberView> all = members.stream()
                .map(id -> {
                    AuthApi.UserView user = usersById.get(id);
                    return new TeamMemberView(id,
                            user == null ? null : user.userNo(),
                            user == null ? null : user.wallet(),
                            loginNames.get(id),
                            user == null ? null : user.nickname(),
                            user == null ? List.of() : user.roles());
                })
                .sorted(java.util.Comparator.comparing(TeamMemberView::userNo,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        int from = Math.min((safePage - 1) * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        return new TeamMembersView(ownerView, all.size(), safePage, safeSize, all.subList(from, to));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResult<AdminYieldView> searchYields(String keyword, Instant createdFrom, Instant createdTo,
                                                   int page, int size) {
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<UUID> userIds = null;
        if (keyword != null && !keyword.isBlank()) {
            List<AuthApi.UserView> matches = searchUsers(keyword);
            if (matches.isEmpty()) {
                return new PageResult<>(List.of(), safePage, safeSize, 0);
            }
            userIds = matches.stream().map(AuthApi.UserView::id).toList();
        }
        Page<PointsLedger> found = yieldSearchRepository.search(userIds, createdFrom, createdTo,
                PageRequest.of(safePage - 1, safeSize));
        List<UUID> rowUserIds = found.getContent().stream().map(PointsLedger::getUserId).distinct().toList();
        Map<UUID, AuthApi.UserView> usersById = userApi.findByIds(rowUserIds);
        Map<UUID, String> loginNames = userApi.findLoginNames(rowUserIds);
        List<UUID> positionIds = found.getContent().stream()
                .map(PointsLedger::getRefId).filter(java.util.Objects::nonNull).distinct().toList();
        Map<UUID, PointsYieldPosition> positionsById = positionIds.isEmpty() ? Map.of()
                : yieldPositions.findByIdIn(positionIds).stream()
                .collect(java.util.stream.Collectors.toMap(PointsYieldPosition::getId,
                        java.util.function.Function.identity()));
        List<AdminYieldView> items = found.getContent().stream()
                .map(ledger -> {
                    AuthApi.UserView user = usersById.get(ledger.getUserId());
                    PointsYieldPosition position = ledger.getRefId() == null ? null
                            : positionsById.get(ledger.getRefId());
                    return new AdminYieldView(ledger.getId(),
                            position == null ? null : RedemptionNumbers.of(position.getRedemptionId()),
                            ledger.getUserId(),
                            user == null ? null : user.userNo(),
                            user == null ? null : user.wallet(),
                            loginNames.get(ledger.getUserId()),
                            user == null ? null : user.nickname(),
                            position == null ? null : position.getProductTitle(),
                            ledger.getDelta(), ledger.getRemark(), ledger.getCreatedAt());
                })
                .toList();
        return new PageResult<>(items, safePage, safeSize, found.getTotalElements());
    }

    @Override
    @Transactional(readOnly = true)
    public TeamSummaryView teamSummary(String identifier) {
        AuthApi.UserView owner = findUserByIdentifier(identifier)
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_USER_NOT_FOUND,
                        "未找到团队所属用户：" + (identifier == null ? "" : identifier.trim())));
        List<UUID> members = referralApi.teamMemberIds(owner.id());
        String loginName = userApi.findLoginNames(List.of(owner.id())).get(owner.id());
        return new TeamSummaryView(owner.id(), owner.wallet(), loginName, owner.nickname(),
                members == null ? 0 : members.size());
    }

    private List<AuthApi.UserView> searchUsers(String keyword) {
        String normalized = keyword.trim();
        if (normalized.matches("\\d+")) {
            try {
                Optional<AuthApi.UserView> byNo = userApi.findByUserNo(Long.parseLong(normalized));
                if (byNo.isPresent()) {
                    return List.of(byNo.get());
                }
            } catch (NumberFormatException ignored) {
                // fall through
            }
        }
        return userApi.search(normalized, 100);
    }

    private Optional<AuthApi.UserView> findUserByIdentifier(String identifier) {
        if (identifier == null || identifier.isBlank()) {
            return Optional.empty();
        }
        String normalized = identifier.trim().toLowerCase(Locale.ROOT);
        if (normalized.matches("\\d+")) {
            try {
                Optional<AuthApi.UserView> byNo = userApi.findByUserNo(Long.parseLong(normalized));
                if (byNo.isPresent()) {
                    return byNo;
                }
            } catch (NumberFormatException ignored) {
                // 超长数字按账号继续查
            }
        }
        return userApi.findByLoginName(normalized);
    }

    private static PointsRedemptionStatus parseRedemptionStatus(String status) {
        if (status == null || status.isBlank()) {
            return null;
        }
        try {
            return PointsRedemptionStatus.valueOf(status.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "不支持的兑换状态：" + status);
        }
    }

    /**
     * 后台发放/查询既支持钱包地址，也支持账号密码注册用户的登录名。
     */
    private AuthApi.UserView requireUserByIdentifier(String identifier) {
        return findUserByIdentifier(identifier)
                .orElseThrow(() -> new BizException(PointsErrorCode.POINTS_USER_NOT_FOUND,
                        "未找到该用户ID或账号对应的用户：" + (identifier == null ? "" : identifier.trim())));
    }

    private static PointsProductStatus parseStatus(String raw) {
        try {
            return PointsProductStatus.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException ex) {
            throw new BizException(PointsErrorCode.POINTS_STATUS_INVALID, "status must be ACTIVE or INACTIVE");
        }
    }

    /**
     * 封面地址：新上传的图片先经后台 media 接口存入 MinIO，这里只保存返回的 URL。
     * 兼容历史数据：早期 base64 data URL 仍接受（≤200KB），编辑时原样保留。
     */
    private static String resolveCoverUrl(String coverUrl, String fallback) {
        String url = coverUrl == null ? null : coverUrl.trim();
        if (url != null && !url.isEmpty()) {
            if (url.startsWith("data:")) {
                java.util.regex.Matcher matcher = COVER_DATA_URL.matcher(url);
                if (!matcher.matches()) {
                    throw new BizException(CommonErrorCode.VALIDATION_FAILED,
                            "封面图片格式不支持，请上传 PNG/JPEG/WebP/GIF");
                }
                try {
                    byte[] bytes = java.util.Base64.getDecoder().decode(matcher.group(2));
                    if (bytes.length > MAX_COVER_BYTES) {
                        throw new BizException(CommonErrorCode.VALIDATION_FAILED, "历史 base64 封面不能超过 200KB");
                    }
                } catch (IllegalArgumentException ex) {
                    throw new BizException(CommonErrorCode.VALIDATION_FAILED, "封面图片数据无效");
                }
            }
            return url;
        }
        if (fallback != null && !fallback.isBlank()) {
            return fallback;
        }
        throw new BizException(CommonErrorCode.VALIDATION_FAILED, "请上传封面图片或填写图片地址");
    }

    private static void requireUser(UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
    }

    private ProductView toProductView(PointsProduct product, UUID userIdOrNull) {
        int redeemedByMe = userIdOrNull == null ? 0
                : (int) redemptions.sumQuantityByUserIdAndProductId(userIdOrNull, product.getId());
        return new ProductView(product.getId(), product.getTitle(), product.getSubtitle(),
                product.getCoverUrl(), product.getPointsPrice(), product.getStock(), product.getExchanged(),
                product.getPerUserLimit(), product.getStatus().name(), product.getSort(),
                product.getCreatedAt(), redeemedByMe);
    }

    private static RedemptionView toRedemptionView(PointsRedemption redemption) {
        return new RedemptionView(redemption.getId(), RedemptionNumbers.of(redemption.getId()), redemption.getProductId(),
                redemption.getProductTitle(), redemption.getPointsCost(), redemption.getQuantity(),
                redemption.getStatus().name(), redemption.getCreatedAt());
    }

    private static String redemptionNo(UUID id) {
        return "RD" + id.toString().replace("-", "").substring(0, 12).toUpperCase();
    }

    private static LedgerView toLedgerView(PointsLedger ledger) {
        return new LedgerView(ledger.getId(), ledger.getType().name(), ledger.getDelta(),
                ledger.getBalanceAfter(), ledger.getRefType(), ledger.getRefId(), ledger.getRemark(),
                ledger.getCreatedAt());
    }

    private static PointsAdminView toAdminView(PointsAccount account, AuthApi.UserView user) {
        return new PointsAdminView(user.id(), user.userNo(), user.wallet(), user.nickname(),
                account.getBalance(), account.getEarnedTotal(), account.getSpentTotal());
    }
}
