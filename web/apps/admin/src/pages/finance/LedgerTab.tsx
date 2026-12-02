import { useState } from "react";
import { keepPreviousData, useQuery } from "@tanstack/react-query";
import { Button, Card, DatePicker, Input, Select, Space, Table, message } from "antd";
import type { ColumnsType } from "antd/es/table";
import { exportLedgerEntries, listLedgerEntries, type LedgerEntryView } from "../../lib/api";
import type { MinorValue } from "../../lib/format";
import { formatDateTime } from "../../lib/format";
import { LEDGER_ENTRY_LABELS, LEDGER_STATUS_LABELS, statusOptions } from "../../lib/status";
import { useTableQuery } from "../../lib/useTableQuery";
import { AmountText, IdText, StatusTag, TxLink } from "../../components/Cells";
import { EmptyState, ErrorState, errorText } from "../../components/QueryStates";

const INITIAL_FILTERS = { merchantId: "", orderId: "", entryType: "", status: "", createdFrom: "", createdTo: "" };

type LedgerFilters = typeof INITIAL_FILTERS;

const ENTRY_OPTIONS = statusOptions(LEDGER_ENTRY_LABELS, "全部类型");
const STATUS_OPTIONS = statusOptions(LEDGER_STATUS_LABELS);

const columns: ColumnsType<LedgerEntryView> = [
  { title: "发生时间", dataIndex: "createdAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
  {
    title: "类型",
    dataIndex: "entryType",
    width: 100,
    render: (value: string) => <StatusTag status={value} labels={LEDGER_ENTRY_LABELS} />,
  },
  {
    title: "金额",
    dataIndex: "amountMinor",
    width: 140,
    align: "right",
    render: (value: MinorValue) => <AmountText value={value} strong />,
  },
  {
    title: "状态",
    dataIndex: "status",
    width: 110,
    render: (value: string) => <StatusTag status={value} labels={LEDGER_STATUS_LABELS} />,
  },
  { title: "商户", dataIndex: "merchantId", width: 160, render: (value?: string | null) => <IdText value={value} /> },
  { title: "关联订单", dataIndex: "orderId", width: 160, render: (value?: string | null) => <IdText value={value} /> },
  {
    title: "可入账时间",
    dataIndex: "availableAt",
    width: 170,
    render: (value?: string | null) => formatDateTime(value),
  },
  {
    title: "关联交易",
    dataIndex: "txHash",
    width: 170,
    render: (value?: string | null) => <TxLink hash={value} />,
  },
];

export function LedgerTab() {
  const table = useTableQuery<LedgerFilters>("finance-ledger", INITIAL_FILTERS);
  const [merchantInput, setMerchantInput] = useState(table.filters.merchantId);
  const [orderInput, setOrderInput] = useState(table.filters.orderId);
  const [rangeKey, setRangeKey] = useState(0);
  const [exporting, setExporting] = useState(false);

  const entries = useQuery({
    queryKey: ["admin", "finance", "ledger", table.page, table.size, table.filters],
    queryFn: () =>
      listLedgerEntries({
        merchantId: table.filters.merchantId,
        orderId: table.filters.orderId,
        entryType: table.filters.entryType,
        status: table.filters.status,
        createdFrom: table.filters.createdFrom,
        createdTo: table.filters.createdTo,
        page: table.page,
        size: table.size,
      }),
    placeholderData: keepPreviousData,
  });

  function applyTextFilters() {
    table.setFilters({ merchantId: merchantInput.trim(), orderId: orderInput.trim() });
  }

  const total = entries.data?.total ?? 0;

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space wrap size={12}>
          <Input
            allowClear
            style={{ width: 220 }}
            addonBefore="商户"
            value={merchantInput}
            placeholder="商户 ID"
            onChange={(event) => setMerchantInput(event.target.value)}
            onPressEnter={applyTextFilters}
          />
          <Input
            allowClear
            style={{ width: 220 }}
            addonBefore="订单"
            value={orderInput}
            placeholder="订单 ID"
            onChange={(event) => setOrderInput(event.target.value)}
            onPressEnter={applyTextFilters}
          />
          <Select
            style={{ width: 130 }}
            value={table.filters.entryType}
            options={ENTRY_OPTIONS}
            onChange={(value: string) => table.setFilters({ entryType: value })}
          />
          <Select
            style={{ width: 130 }}
            value={table.filters.status}
            options={STATUS_OPTIONS}
            onChange={(value: string) => table.setFilters({ status: value })}
          />
          <DatePicker.RangePicker
            key={rangeKey}
            style={{ width: 260 }}
            placeholder={["入账开始", "入账结束"]}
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
          <Button
            onClick={() => {
              setMerchantInput("");
              setOrderInput("");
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
              void exportLedgerEntries(table.filters)
                .then(() => message.success("结算账本已导出"))
                .catch((error) => message.error(errorText(error)))
                .finally(() => setExporting(false));
            }}
          >
            导出 CSV
          </Button>
        </Space>
      </Card>

      <Card>
        {entries.isError ? (
          <ErrorState error={entries.error} onRetry={() => void entries.refetch()} />
        ) : (
          <Table<LedgerEntryView>
            rowKey="id"
            size="middle"
            loading={entries.isLoading}
            columns={columns}
            dataSource={entries.data?.items ?? []}
            scroll={{ x: 1200 }}
            locale={{ emptyText: <EmptyState description="暂无结算账本记录" /> }}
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
