import { useState } from "react";
import { Tabs } from "antd";
import { PageShell } from "../../components/PageShell";
import { ReconTab } from "./ReconTab";
import { PaymentsTab } from "./PaymentsTab";
import { LedgerTab } from "./LedgerTab";
import { PayoutsTab } from "./PayoutsTab";

export function FinancePage() {
  const [activeKey, setActiveKey] = useState("recon");

  return (
    <PageShell
      title="财务对账"
      breadcrumb={["财务中心"]}
      description="核对链上支付与订单状态、查询结算账本，并审批/取消商户提现。金额均为 USDT（6 位小数）。"
    >
      <Tabs
        activeKey={activeKey}
        onChange={setActiveKey}
        items={[
          { key: "recon", label: "对账报告", children: <ReconTab /> },
          { key: "payments", label: "支付流水", children: <PaymentsTab /> },
          { key: "ledger", label: "结算账本", children: <LedgerTab /> },
          { key: "payouts", label: "提现", children: <PayoutsTab /> },
        ]}
      />
    </PageShell>
  );
}
