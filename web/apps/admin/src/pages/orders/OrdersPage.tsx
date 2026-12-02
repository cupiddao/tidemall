import { useState } from "react";
import { Tabs } from "antd";
import { PageShell } from "../../components/PageShell";
import { OrderSearchTab } from "./OrderSearchTab";
import { AfterSaleTab } from "./AfterSaleTab";

export function OrdersPage() {
  const [activeKey, setActiveKey] = useState("orders");

  return (
    <PageShell
      title="订单与仲裁"
      breadcrumb={["交易中心"]}
      description="查询平台全量订单、查看订单快照与链上支付信息，并处理售后仲裁申请。"
    >
      <Tabs
        activeKey={activeKey}
        onChange={setActiveKey}
        items={[
          { key: "orders", label: "订单查询", children: <OrderSearchTab /> },
          { key: "aftersales", label: "售后仲裁", children: <AfterSaleTab /> },
        ]}
      />
    </PageShell>
  );
}
