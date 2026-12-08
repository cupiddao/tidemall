package com.tidemall.points.app;

import com.tidemall.common.core.BizException;
import com.tidemall.common.core.CommonErrorCode;
import com.tidemall.points.api.PointsYieldApi;
import com.tidemall.points.domain.PointsAccount;
import com.tidemall.points.domain.PointsAccountRepository;
import com.tidemall.points.domain.PointsLedger;
import com.tidemall.points.domain.PointsLedgerRepository;
import com.tidemall.points.domain.PointsLedgerType;
import com.tidemall.points.domain.PointsSetting;
import com.tidemall.points.domain.PointsSettingRepository;
import com.tidemall.points.domain.PointsYieldPosition;
import com.tidemall.points.domain.PointsYieldPositionRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigInteger;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PointsYieldService implements PointsYieldApi {

    private static final BigInteger MONTHLY_BPS = BigInteger.valueOf(10000L);
    private static final BigInteger DAYS_PER_MONTH = BigInteger.valueOf(30L);
    private static final BigInteger PERIOD_DAYS_BIG = BigInteger.valueOf(10L);

    private final PointsSettingRepository settings;
    private final PointsYieldPositionRepository positions;
    private final PointsAccountRepository accounts;
    private final PointsLedgerRepository ledgers;
    private final TransactionTemplate transactionTemplate;

    public PointsYieldService(PointsSettingRepository settings, PointsYieldPositionRepository positions,
                              PointsAccountRepository accounts, PointsLedgerRepository ledgers,
                              PlatformTransactionManager transactionManager) {
        this.settings = settings;
        this.positions = positions;
        this.accounts = accounts;
        this.ledgers = ledgers;
        this.transactionTemplate = new TransactionTemplate(transactionManager);
    }

    @Override
    @Transactional(readOnly = true)
    public YieldSettingsView settings() {
        return toSettingsView();
    }

    @Override
    @Transactional
    public YieldSettingsView updateSettings(UpdateYieldSettingsCommand command) {
        if (command.monthlyRateBps() < 0 || command.monthlyRateBps() > 10000) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "月化率需在 0%-100% 之间");
        }
        PointsSetting setting = settings.findSingleton().orElseGet(PointsSetting::initial);
        setting.changeMonthlyRate(command.monthlyRateBps());
        settings.save(setting);
        return new YieldSettingsView(setting.getMonthlyRateBps(), setting.getPointsPerUsdt(),
                setting.getUpdatedAt());
    }

    @Override
    @Transactional(readOnly = true)
    public YieldOverviewView overview(UUID userId) {
        if (userId == null) {
            throw new BizException(CommonErrorCode.VALIDATION_FAILED, "userId is required");
        }
        int rateBps = settings.findSingleton().map(PointsSetting::getMonthlyRateBps).orElse(0);
        List<PointsYieldPosition> userPositions = positions.findByUserIdOrderByCreatedAtDesc(userId);
        List<YieldPositionView> views = userPositions.stream()
                .map(position -> toPositionView(position, rateBps))
                .toList();
        long totalPrincipal = userPositions.stream().mapToLong(PointsYieldPosition::getPrincipal).sum();
        long totalYield = userPositions.stream().mapToLong(PointsYieldPosition::getTotalYield).sum();
        int activeCount = (int) userPositions.stream().filter(PointsYieldPosition::isActive).count();
        Map<UUID, String> redemptionNos = userPositions.stream()
                .collect(java.util.stream.Collectors.toMap(PointsYieldPosition::getId,
                        position -> RedemptionNumbers.of(position.getRedemptionId()), (a, b) -> a));
        List<YieldRecordView> records = ledgers
                .findTop50ByUserIdAndTypeOrderByCreatedAtDesc(userId, PointsLedgerType.YIELD).stream()
                .map(ledger -> new YieldRecordView(ledger.getId(),
                        ledger.getRefId() == null ? null : redemptionNos.get(ledger.getRefId()),
                        ledger.getDelta(), ledger.getRemark(), ledger.getCreatedAt()))
                .toList();
        return new YieldOverviewView(rateBps, TOTAL_PERIODS, totalPrincipal, totalYield, activeCount,
                views, records);
    }

    @Override
    public int accrueDue(int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 500);
        List<PointsYieldPosition> due = positions.findDue(
                com.tidemall.points.domain.PointsYieldStatus.ACTIVE, Instant.now(),
                PageRequest.of(0, safeLimit));
        int paid = 0;
        for (PointsYieldPosition position : due) {
            Boolean changed = transactionTemplate.execute(status -> accrueOne(position.getId()));
            if (Boolean.TRUE.equals(changed)) {
                paid++;
            }
        }
        return paid;
    }

    private boolean accrueOne(UUID positionId) {
        PointsYieldPosition position = positions.findByIdForUpdate(positionId).orElse(null);
        if (position == null || !position.isActive()) {
            return false;
        }
        int rateBps = settings.findSingleton().map(PointsSetting::getMonthlyRateBps).orElse(0);
        Instant now = Instant.now();
        boolean changed = false;
        while (position.isActive() && !position.getNextPayoutAt().isAfter(now)) {
            PeriodYield yield = computePeriodYield(position.getPrincipal(), rateBps,
                    position.getYieldRemainder());
            if (yield.amount() > 0) {
                accounts.ensureExists(position.getUserId());
                PointsAccount account = accounts.findByIdForUpdate(position.getUserId())
                        .orElseGet(() -> PointsAccount.open(position.getUserId()));
                account.credit(yield.amount());
                accounts.save(account);
                int period = position.getPeriodsPaid() + 1;
                ledgers.save(PointsLedger.yield(position.getUserId(), yield.amount(),
                        account.getBalance(), position.getId(),
                        "积分产出（第 " + period + "/" + TOTAL_PERIODS + " 期）"));
            }
            position.payPeriod(yield.amount(), yield.remainder());
            changed = true;
        }
        if (changed) {
            positions.save(position);
        }
        return changed;
    }

    private YieldSettingsView toSettingsView() {
        PointsSetting setting = settings.findSingleton().orElse(null);
        if (setting == null) {
            return new YieldSettingsView(0, 100, null);
        }
        return new YieldSettingsView(setting.getMonthlyRateBps(), setting.getPointsPerUsdt(),
                setting.getUpdatedAt());
    }

    private static YieldPositionView toPositionView(PointsYieldPosition position, int rateBps) {
        PeriodYield estimated = computePeriodYield(position.getPrincipal(), rateBps, 0);
        return new YieldPositionView(position.getId(), position.getRedemptionId(),
                RedemptionNumbers.of(position.getRedemptionId()), position.getProductTitle(),
                position.getPrincipal(), position.getTotalYield(), estimated.amount(),
                position.getPeriodsPaid(), position.getTotalPeriods(), position.getStatus().name(),
                position.getStartsAt(), position.getNextPayoutAt(), position.getEndsAt());
    }

    /**
     * 每期产出 = 本金 × 月化bps / 10000 × 10/30，余数留到下一期，避免小额仓位永远取整为 0。
     */
    private static PeriodYield computePeriodYield(long principal, int rateBps, long remainder) {
        BigInteger numerator = BigInteger.valueOf(principal)
                .multiply(BigInteger.valueOf(rateBps))
                .multiply(PERIOD_DAYS_BIG)
                .add(BigInteger.valueOf(remainder));
        BigInteger denominator = MONTHLY_BPS.multiply(DAYS_PER_MONTH);
        long amount = numerator.divide(denominator).longValueExact();
        long nextRemainder = numerator.mod(denominator).longValueExact();
        return new PeriodYield(amount, nextRemainder);
    }

    private record PeriodYield(long amount, long remainder) {
    }
}
