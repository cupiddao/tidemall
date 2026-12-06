package com.tidemall.points.app;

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
import com.tidemall.points.domain.PointsYieldStatus;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PointsYieldServiceTest {

    @Mock
    private PointsSettingRepository settings;
    @Mock
    private PointsYieldPositionRepository positions;
    @Mock
    private PointsAccountRepository accounts;
    @Mock
    private PointsLedgerRepository ledgers;
    @Mock
    private PlatformTransactionManager transactionManager;

    private PointsYieldService service;
    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        service = new PointsYieldService(settings, positions, accounts, ledgers, transactionManager);
    }

    @Test
    void settingsDefaultToZeroWhenMissing() {
        when(settings.findSingleton()).thenReturn(Optional.empty());

        PointsYieldApi.YieldSettingsView view = service.settings();

        assertThat(view.monthlyRateBps()).isZero();
    }

    @Test
    void updateSettingsPersistsMonthlyRate() {
        PointsSetting setting = PointsSetting.initial();
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(settings.save(any(PointsSetting.class))).thenAnswer(inv -> inv.getArgument(0));

        PointsYieldApi.YieldSettingsView view = service.updateSettings(
                new PointsYieldApi.UpdateYieldSettingsCommand(500, 100));

        assertThat(view.monthlyRateBps()).isEqualTo(500);
        assertThat(setting.getMonthlyRateBps()).isEqualTo(500);
    }

    @Test
    void accruesOnePeriodWithCurrentMonthlyRate() {
        Instant now = Instant.now();
        PointsYieldPosition position = PointsYieldPosition.start(userId, UUID.randomUUID(),
                "积分理财券", 1000, now.minusSeconds(11L * 24 * 3600));
        PointsSetting setting = PointsSetting.initial();
        setting.changeMonthlyRate(600); // 6%/月 → 每期 1000*6%*10/30 = 20
        PointsAccount account = PointsAccount.open(userId);
        when(positions.findDue(eq(PointsYieldStatus.ACTIVE), any(), any(Pageable.class)))
                .thenReturn(List.of(position));
        when(positions.findByIdForUpdate(position.getId())).thenReturn(Optional.of(position));
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ledgers.save(any(PointsLedger.class))).thenAnswer(inv -> inv.getArgument(0));
        when(positions.save(any(PointsYieldPosition.class))).thenAnswer(inv -> inv.getArgument(0));

        int paid = service.accrueDue(10);

        assertThat(paid).isEqualTo(1);
        assertThat(position.getPeriodsPaid()).isEqualTo(1);
        assertThat(position.getTotalYield()).isEqualTo(20);
        assertThat(account.getBalance()).isEqualTo(20);
        ArgumentCaptor<PointsLedger> ledgerCaptor = ArgumentCaptor.forClass(PointsLedger.class);
        verify(ledgers).save(ledgerCaptor.capture());
        assertThat(ledgerCaptor.getValue().getType()).isEqualTo(PointsLedgerType.YIELD);
        assertThat(ledgerCaptor.getValue().getDelta()).isEqualTo(20);
        assertThat(ledgerCaptor.getValue().getRefId()).isEqualTo(position.getId());
    }

    @Test
    void finishesAfterEighteenPeriods() {
        Instant now = Instant.now();
        PointsYieldPosition position = PointsYieldPosition.start(userId, UUID.randomUUID(),
                "积分理财券", 1000, now.minusSeconds(181L * 24 * 3600));
        PointsSetting setting = PointsSetting.initial();
        setting.changeMonthlyRate(600);
        PointsAccount account = PointsAccount.open(userId);
        when(positions.findDue(eq(PointsYieldStatus.ACTIVE), any(), any(Pageable.class)))
                .thenReturn(List.of(position));
        when(positions.findByIdForUpdate(position.getId())).thenReturn(Optional.of(position));
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(accounts.findByIdForUpdate(userId)).thenReturn(Optional.of(account));
        when(accounts.save(any(PointsAccount.class))).thenAnswer(inv -> inv.getArgument(0));
        when(ledgers.save(any(PointsLedger.class))).thenAnswer(inv -> inv.getArgument(0));
        when(positions.save(any(PointsYieldPosition.class))).thenAnswer(inv -> inv.getArgument(0));

        service.accrueDue(10);

        assertThat(position.getPeriodsPaid()).isEqualTo(18);
        assertThat(position.getStatus()).isEqualTo(PointsYieldStatus.FINISHED);
        assertThat(position.getTotalYield()).isEqualTo(360);
        assertThat(account.getBalance()).isEqualTo(360);
    }

    @Test
    void overviewAggregatesPrincipalYieldAndRecords() {
        Instant now = Instant.now();
        PointsYieldPosition active = PointsYieldPosition.start(userId, UUID.randomUUID(),
                "积分理财券", 1000, now.minusSeconds(11L * 24 * 3600));
        PointsYieldPosition finished = PointsYieldPosition.start(userId, UUID.randomUUID(),
                "已结束券", 500, now.minusSeconds(200L * 24 * 3600));
        while (finished.isActive()) {
            finished.payPeriod(0, 0);
        }
        PointsSetting setting = PointsSetting.initial();
        setting.changeMonthlyRate(600);
        PointsLedger record = PointsLedger.yield(userId, 20, 20, active.getId(), "积分产出（第 1/18 期）");
        when(settings.findSingleton()).thenReturn(Optional.of(setting));
        when(positions.findByUserIdOrderByCreatedAtDesc(userId)).thenReturn(List.of(active, finished));
        when(ledgers.findTop50ByUserIdAndTypeOrderByCreatedAtDesc(userId, PointsLedgerType.YIELD))
                .thenReturn(List.of(record));

        PointsYieldApi.YieldOverviewView view = service.overview(userId);

        assertThat(view.monthlyRateBps()).isEqualTo(600);
        assertThat(view.totalPeriods()).isEqualTo(18);
        assertThat(view.totalPrincipal()).isEqualTo(1500);
        assertThat(view.totalYield()).isZero();
        assertThat(view.activeCount()).isEqualTo(1);
        assertThat(view.positions()).hasSize(2);
        assertThat(view.records()).hasSize(1);
        assertThat(view.records().get(0).points()).isEqualTo(20);
    }
}
