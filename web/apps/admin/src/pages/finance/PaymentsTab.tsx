import { useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Button, Card, DatePicker, Input, Select, Space, Table, Typography, message } from "antd";
import type { ColumnsType } from "antd/es/table";
import { exportFinancePayments, listFinancePayments, type PaymentIntentView } from "../../lib/api";
import type { MinorValue } from "../../lib/format";
import { formatDateTime } from "../../lib/format";
import { PAYMENT_STATUS_LABELS, statusOptions } from "../../lib/status";
import { useTableQuery } from "../../lib/useTableQuery";
import { AmountText, StatusTag, TxLink } from "../../components/Cells";
import { EmptyState, ErrorState, errorText } from "../../components/QueryStates";

const INITIAL_FILTERS = { status: "", orderNo: "", createdFrom: "", createdTo: "" };

type PaymentFilters = typeof INITIAL_FILTERS;

const STATUS_OPTIONS = statusOptions(PAYMENT_STATUS_LABELS);

const columns: ColumnsType<PaymentIntentView> = [
  {
    title: "订单号",
    dataIndex: "orderNo",
    width: 200,
    render: (value?: string) => (value ? <Typography.Text copyable>{value}</Typography.Text> : "-"),
  },
  {
    title: "支付状态",
    dataIndex: "status",
    width: 120,
    render: (value: string) => <StatusTag status={value} labels={PAYMENT_STATUS_LABELS} />,
  },
  {
    title: "支付金额",
    dataIndex: "amountMinor",
    width: 140,
    align: "right",
    render: (value: MinorValue) => <AmountText value={value} strong />,
  },
  { title: "链 ID", dataIndex: "chainId", width: 90 },
  {
    title: "交易哈希",
    dataIndex: "txHash",
    width: 180,
    render: (value: string | null | undefined, row) => <TxLink hash={value} chainId={row.chainId} />,
  },
  {
    title: "确认数",
    dataIndex: "confirmations",
    width: 110,
    align: "right",
    render: (value: number | null | undefined, row) =>
      value === null || value === undefined ? "-" : `${value}/${row.requiredConfirmations ?? "-"}`,
  },
  { title: "过期时间", dataIndex: "expiresAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
  { title: "确认时间", dataIndex: "confirmedAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
  {
    title: "退款交易",
    dataIndex: "refundTxHash",
    width: 180,
    render: (value: string | null | undefined, row) => <TxLink hash={value} chainId={row.chainId} />,
  },
];

export function PaymentsTab() {
  const table = useTableQuery<PaymentFilters>("finance-payments", INITIAL_FILTERS);
  const [orderNoInput, setOrderNoInput] = useState(table.filters.orderNo);
  const [rangeKey, setRangeKey] = useState(0);
  const [exporting, setExporting] = useState(false);

  const payments = useQuery({
    queryKey: ["admin", "finance", "payments", table.page, table.size, table.filters],
    queryFn: () =>
      listFinancePayments({
        status: table.filters.status,
        orderNo: table.filters.orderNo,
        createdFrom: table.filters.createdFrom,
        createdTo: table.filters.createdTo,
        page: table.page,
        size: table.size,
      }),
    placeholderData: keepPreviousData,
  });

  function applyFilters() {
    table.setFilters({ orderNo: orderNoInput.trim() });
  }

  const total = payments.data?.total ?? 0;

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space wrap size={12}>
          <Input
            allowClear
            style={{ width: 240 }}
            addonBefore="订单号"
            value={orderNoInput}
            placeholder="输入订单号"
            onChange={(event) => setOrderNoInput(event.target.value)}
            onPressEnter={applyFilters}
          />
          <Select
            style={{ width: 150 }}
            value={table.filters.status}
            options={STATUS_OPTIONS}
            onChange={(value: string) => table.setFilters({ status: value })}
          />
          <DatePicker.RangePicker
            key={rangeKey}
            style={{ width: 260 }}
            placeholder={["支付开始", "支付结束"]}
            onChange={(_dates, dateStrings) =>
              table.setFilters({
                createdFrom: dateStrings[0] ? `${dateStrings[0]}T00:00:00Z` : "",
                createdTo: dateStrings[1] ? `${dateStrings[1]}T23:59:59Z` : "",
              })
            }
          />
          <Button type="primary" onClick={applyFilters}>
            查询
          </Button>
          <Button
            onClick={() => {
              setOrderNoInput("");
              setRangeKey((value) => value + 1);
              table.reset();
            }}
          >
            重置
          </Button>
          <Button
            loading={exporting}
            onClick={() => {
              setExporting(true);
              void exportFinancePayments(table.filters)
                .then(() => message.success("支付流水已导出"))
                .catch((error) => message.error(errorText(error)))
                .finally(() => setExporting(false));
            }}
          >
            导出 CSV
          </Button>
        </Space>
      </Card>

      <Card>
        {payments.isError ? (
          <ErrorState error={payments.error} onRetry={() => void payments.refetch()} />
        ) : (
          <Table<PaymentIntentView>
            rowKey="id"
            size="middle"
            loading={payments.isLoading}
            columns={columns}
            dataSource={payments.data?.items ?? []}
            scroll={{ x: 1400 }}
            locale={{ emptyText: <EmptyState description="暂无支付流水" /> }}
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
    </div>
  );
}
