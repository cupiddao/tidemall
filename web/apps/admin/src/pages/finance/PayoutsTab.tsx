import { useState } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Card, DatePicker, Input, Select, Space, Table, Typography, message } from "antd";
import type { ColumnsType } from "antd/es/table";
import { shortenAddress } from "@tidemall/shared";
import { cancelPayout, exportPayouts, listPayouts, type PayoutView } from "../../lib/api";
import type { MinorValue } from "../../lib/format";
import { formatDateTime, formatMinor } from "../../lib/format";
import { PAYOUT_STATUS_LABELS, statusOptions } from "../../lib/status";
import { useTableQuery } from "../../lib/useTableQuery";
import { usePermission } from "../../lib/permission";
import { AmountText, IdText, StatusTag, TxLink } from "../../components/Cells";
import { EmptyState, ErrorState, errorText } from "../../components/QueryStates";
import { SensitiveActionModal } from "../../components/SensitiveActionModal";

const INITIAL_FILTERS = { merchantId: "", status: "", createdFrom: "", createdTo: "" };

type PayoutFilters = typeof INITIAL_FILTERS;

const STATUS_OPTIONS = statusOptions(PAYOUT_STATUS_LABELS);
const CANCELLABLE = new Set(["REQUESTED", "SUBMITTED"]);

export function PayoutsTab() {
  const queryClient = useQueryClient();
  const table = useTableQuery<PayoutFilters>("finance-payouts", INITIAL_FILTERS);
  const [merchantInput, setMerchantInput] = useState(table.filters.merchantId);
  const [pending, setPending] = useState<PayoutView | null>(null);
  const [rangeKey, setRangeKey] = useState(0);
  const [exporting, setExporting] = useState(false);
  const { allowed: canCancel } = usePermission("finance:payout-cancel");

  const payouts = useQuery({
    queryKey: ["admin", "finance", "payouts", table.page, table.size, table.filters],
    queryFn: () =>
      listPayouts({
        merchantId: table.filters.merchantId,
        status: table.filters.status,
        createdFrom: table.filters.createdFrom,
        createdTo: table.filters.createdTo,
        page: table.page,
        size: table.size,
      }),
    placeholderData: keepPreviousData,
  });

  const cancelMutation = useMutation({
    mutationFn: (vars: { payoutNo: string; reason: string }) => cancelPayout(vars.payoutNo, vars.reason),
    onSuccess: () => {
      message.success("提现申请已取消");
      setPending(null);
      void queryClient.invalidateQueries({ queryKey: ["admin", "finance", "payouts"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "finance", "ledger"] });
    },
    onError: (error) => {
      message.error(errorText(error));
    },
  });

  const columns: ColumnsType<PayoutView> = [
    {
      title: "提现单号",
      dataIndex: "payoutNo",
      width: 190,
      render: (value: string) => <Typography.Text copyable>{value}</Typography.Text>,
    },
    { title: "商户", dataIndex: "merchantId", width: 160, render: (value?: string | null) => <IdText value={value} /> },
    {
      title: "收款地址",
      dataIndex: "payoutAddress",
      width: 190,
      render: (value?: string | null) =>
        value ? <Typography.Text copyable={{ text: value }}>{shortenAddress(value)}</Typography.Text> : "-",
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
      width: 120,
      render: (value: string) => <StatusTag status={value} labels={PAYOUT_STATUS_LABELS} />,
    },
    {
      title: "链上交易",
      dataIndex: "txHash",
      width: 180,
      render: (value: string | null | undefined, row) => <TxLink hash={value} chainId={row.chainId} />,
    },
    {
      title: "提交时间",
      dataIndex: "submittedAt",
      width: 170,
      render: (value?: string | null) => formatDateTime(value),
    },
    {
      title: "确认时间",
      dataIndex: "confirmedAt",
      width: 170,
      render: (value?: string | null) => formatDateTime(value),
    },
    { title: "创建时间", dataIndex: "createdAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
    {
      title: "操作",
      key: "action",
      width: 110,
      fixed: "right",
      render: (_value, row) =>
        CANCELLABLE.has(row.status) && canCancel ? (
          <Button size="small" danger onClick={() => setPending(row)}>
            取消
          </Button>
        ) : (
          <Typography.Text type="secondary">-</Typography.Text>
        ),
    },
  ];

  const total = payouts.data?.total ?? 0;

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
            onPressEnter={() => table.setFilters({ merchantId: merchantInput.trim() })}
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
            placeholder={["申请开始", "申请结束"]}
            onChange={(_dates, dateStrings) =>
              table.setFilters({
                createdFrom: dateStrings[0] ? `${dateStrings[0]}T00:00:00Z` : "",
                createdTo: dateStrings[1] ? `${dateStrings[1]}T23:59:59Z` : "",
              })
            }
          />
          <Button type="primary" onClick={() => table.setFilters({ merchantId: merchantInput.trim() })}>
            查询
          </Button>
          <Button
            onClick={() => {
              setMerchantInput("");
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
              void exportPayouts(table.filters)
                .then(() => message.success("提现记录已导出"))
                .catch((error) => message.error(errorText(error)))
                .finally(() => setExporting(false));
            }}
          >
            导出 CSV
          </Button>
          <Typography.Text type="secondary">取消仅对「待审批 / 已提交链上」生效，余额与冻结校验由后端执行。</Typography.Text>
        </Space>
      </Card>

      <Card>
        {payouts.isError ? (
          <ErrorState error={payouts.error} onRetry={() => void payouts.refetch()} />
        ) : (
          <Table<PayoutView>
            rowKey="id"
            size="middle"
            loading={payouts.isLoading}
            columns={columns}
            dataSource={payouts.data?.items ?? []}
            scroll={{ x: 1600 }}
            locale={{ emptyText: <EmptyState description="暂无提现申请" /> }}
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

      <SensitiveActionModal
        open={pending !== null}
        title="取消提现申请"
        description={
          pending
            ? `提现单 ${pending.payoutNo} · 金额 ${formatMinor(pending.amountMinor)} · 收款地址 ${shortenAddress(
                pending.payoutAddress,
              )}`
            : undefined
        }
        auditHint="取消后该笔冻结金额由后端释放并重新校验余额，理由将写入审计日志。"
        confirmText="确认取消"
        danger
        loading={cancelMutation.isPending}
        onCancel={() => setPending(null)}
        onSubmit={(reason) => {
          if (!pending) return;
          cancelMutation.mutate({ payoutNo: pending.payoutNo, reason });
        }}
      />
    </div>
  );
}
