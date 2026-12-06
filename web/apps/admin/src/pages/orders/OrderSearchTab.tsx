import { useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Button, Card, DatePicker, Input, Select, Space, Table, Typography } from "antd";
import type { ColumnsType } from "antd/es/table";
import { getPointsYieldSettings, listOrders, type AdminOrderSummary } from "../../lib/api";
import { formatDateTime } from "../../lib/format";
import { ORDER_STATUS_LABELS, statusOptions } from "../../lib/status";
import { useTableQuery } from "../../lib/useTableQuery";
import { IdText, StatusTag } from "../../components/Cells";
import { EmptyState, ErrorState } from "../../components/QueryStates";
import { OrderDetailDrawer } from "./OrderDetailDrawer";

const INITIAL_FILTERS = {
  status: "",
  orderNo: "",
  merchantId: "",
  buyerId: "",
  walletAddress: "",
  createdFrom: "",
  createdTo: "",
};

type OrderFilters = typeof INITIAL_FILTERS;

const STATUS_OPTIONS = statusOptions(ORDER_STATUS_LABELS);


export function OrderSearchTab() {
  const table = useTableQuery<OrderFilters>("orders", INITIAL_FILTERS);
  const [detailOrderNo, setDetailOrderNo] = useState<string | null>(null);
  const [orderNoInput, setOrderNoInput] = useState(table.filters.orderNo);
  const [buyerInput, setBuyerInput] = useState(table.filters.buyerId);
  const [walletInput, setWalletInput] = useState(table.filters.walletAddress);
  const [rangeKey, setRangeKey] = useState(0);

  const orders = useQuery({
    queryKey: ["admin", "orders", table.page, table.size, table.filters],
    queryFn: () => listOrders({ ...table.filters, page: table.page, size: table.size }),
    placeholderData: keepPreviousData,
  });

  const settings = useQuery({ queryKey: ["admin", "points", "yield-settings"], queryFn: getPointsYieldSettings });
  const rate = settings.data?.pointsPerUsdt ?? 100;
  const points = (value: number) => `${Math.max(1, Math.ceil((Number(value) * rate) / 1_000_000)).toLocaleString("zh-CN")} 积分`;

  const columns: ColumnsType<AdminOrderSummary> = [
    {
      title: "订单号",
      dataIndex: "orderNo",
      width: 200,
      render: (value: string) => <Typography.Text copyable>{value}</Typography.Text>,
    },
    { title: "买家", dataIndex: "buyerId", width: 160, render: (value: string) => <IdText value={value} /> },
    {
      title: "状态",
      dataIndex: "status",
      width: 110,
      render: (value: string) => <StatusTag status={value} labels={ORDER_STATUS_LABELS} />,
    },
    {
      title: "积分金额",
      dataIndex: "totalMinor",
      width: 130,
      align: "right",
      render: (value: number) => points(value),
    },
    { title: "支付时间", dataIndex: "paidAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
    { title: "创建时间", dataIndex: "createdAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
  ];

  function applyTextFilters() {
    table.setFilters({
      orderNo: orderNoInput.trim(),
      buyerId: buyerInput.trim(),
      walletAddress: walletInput.trim(),
    });
  }

  function resetFilters() {
    setOrderNoInput("");
    setBuyerInput("");
    setWalletInput("");
    setRangeKey((value) => value + 1);
    table.reset();
  }

  const actionColumns: ColumnsType<AdminOrderSummary> = [
    ...columns,
    {
      title: "操作",
      key: "action",
      width: 100,
      fixed: "right",
      render: (_value, row) => (
        <Button
          size="small"
          onClick={(event) => {
            event.stopPropagation();
            setDetailOrderNo(row.orderNo);
          }}
        >
          查看详情
        </Button>
      ),
    },
  ];

  const total = orders.data?.total ?? 0;

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space wrap size={12}>
          <Input
            allowClear
            style={{ width: 220 }}
            addonBefore="订单号"
            value={orderNoInput}
            placeholder="输入订单号"
            onChange={(event) => setOrderNoInput(event.target.value)}
            onPressEnter={applyTextFilters}
          />
          <Input
            allowClear
            style={{ width: 200 }}
            addonBefore="买家"
            value={buyerInput}
            placeholder="买家 ID"
            onChange={(event) => setBuyerInput(event.target.value)}
            onPressEnter={applyTextFilters}
          />
          <Input
            allowClear
            style={{ width: 300 }}
            addonBefore="钱包"
            value={walletInput}
            placeholder="0x 开头的买家钱包地址"
            onChange={(event) => setWalletInput(event.target.value)}
            onPressEnter={applyTextFilters}
          />
          <Select
            style={{ width: 140 }}
            value={table.filters.status}
            options={STATUS_OPTIONS}
            onChange={(value: string) => table.setFilters({ status: value })}
          />
          <DatePicker.RangePicker
            key={rangeKey}
            style={{ width: 260 }}
            placeholder={["下单开始", "下单结束"]}
            onChange={(_dates, dateStrings) =>
              table.setFilters({
                createdFrom: dateStrings[0] ? `${dateStrings[0]}T00:00:00Z` : "",
                createdTo: dateStrings[1] ? `${dateStrings[1]}T23:59:59Z` : "",
              })
            }
          />
          <Button type="primary" onClick={applyTextFilters}>
            查询
          </Button>
          <Button onClick={resetFilters}>重置</Button>
        </Space>
      </Card>

      <Card>
        {orders.isError ? (
          <ErrorState error={orders.error} onRetry={() => void orders.refetch()} />
        ) : (
          <Table<AdminOrderSummary>
            rowKey="id"
            size="middle"
            loading={orders.isLoading}
            columns={actionColumns}
            dataSource={orders.data?.items ?? []}
            scroll={{ x: 1500 }}
            locale={{ emptyText: <EmptyState description="暂无订单" /> }}
            onRow={(row) => ({
              onClick: () => setDetailOrderNo(row.orderNo),
              style: { cursor: "pointer" },
            })}
            pagination={{
              current: table.page,
              pageSize: table.size,
              total,
              showSizeChanger: true,
              showTotal: (count) => `共 ${count} 条`,
              onChange: (page, size) => table.setPage(page, size),
            }}
          />
        )}
      </Card>

      <OrderDetailDrawer
        orderNo={detailOrderNo}
        open={detailOrderNo !== null}
        onClose={() => setDetailOrderNo(null)}
      />
    </div>
  );
}
