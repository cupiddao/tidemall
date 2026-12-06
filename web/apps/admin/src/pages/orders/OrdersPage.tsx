import { useState } from "react";
import { Tabs } from "antd";
import { PageShell } from "../../components/PageShell";
import { OrderSearchTab } from "./OrderSearchTab";
import { AfterSaleTab } from "./AfterSaleTab";

export function OrdersPage() {
  const [activeKey, setActiveKey] = useState("orders");

  return (
    <PageShell
      title="订单管理"
      breadcrumb={["商城"]}
      description="查询平台全量订单、查看订单详情与售后仲裁申请（平台自营）。"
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
