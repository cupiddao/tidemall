import { useState } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Card, Select, Space, Table, Typography, message } from "antd";
import type { ColumnsType } from "antd/es/table";
import { decideAfterSale, listAfterSales, type AfterSaleAdminView } from "../../lib/api";
import type { MinorValue } from "../../lib/format";
import { formatDateTime, formatMinor } from "../../lib/format";
import { AFTERSALE_STATUS_LABELS, ORDER_STATUS_LABELS, statusOptions } from "../../lib/status";
import { useTableQuery } from "../../lib/useTableQuery";
import { usePermission } from "../../lib/permission";
import { AmountText, IdText, StatusTag } from "../../components/Cells";
import { EmptyState, ErrorState, errorText } from "../../components/QueryStates";
import { SensitiveActionModal } from "../../components/SensitiveActionModal";
import { OrderDetailDrawer } from "./OrderDetailDrawer";

const INITIAL_FILTERS = { status: "" };

type AfterSaleFilters = typeof INITIAL_FILTERS;

const STATUS_OPTIONS = statusOptions(AFTERSALE_STATUS_LABELS);

interface PendingDecision {
  action: "approve" | "reject";
  row: AfterSaleAdminView;
}

export function AfterSaleTab() {
  const queryClient = useQueryClient();
  const table = useTableQuery<AfterSaleFilters>("aftersales", INITIAL_FILTERS);
  const [pending, setPending] = useState<PendingDecision | null>(null);
  const [detailOrderNo, setDetailOrderNo] = useState<string | null>(null);
  const { allowed: canDecide } = usePermission("aftersale:decide");

  const afterSales = useQuery({
    queryKey: ["admin", "aftersales", table.page, table.size, table.filters],
    queryFn: () =>
      listAfterSales({ status: table.filters.status, page: table.page, size: table.size }),
    placeholderData: keepPreviousData,
  });

  const decision = useMutation({
    mutationFn: (vars: { aftersaleNo: string; action: "approve" | "reject"; note: string }) =>
      decideAfterSale(vars.aftersaleNo, vars.action, vars.note),
    onSuccess: () => {
      message.success("仲裁结果已提交");
      setPending(null);
      void queryClient.invalidateQueries({ queryKey: ["admin", "aftersales"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "orders"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "order"] });
    },
    onError: (error) => {
      message.error(errorText(error));
    },
  });

  const columns: ColumnsType<AfterSaleAdminView> = [
    {
      title: "售后单号",
      dataIndex: "aftersaleNo",
      width: 190,
      render: (value: string) => <Typography.Text copyable>{value}</Typography.Text>,
    },
    {
      title: "订单号",
      dataIndex: "orderNo",
      width: 190,
      render: (value: string) => <Typography.Link onClick={() => setDetailOrderNo(value)}>{value}</Typography.Link>,
    },
    { title: "商户", dataIndex: "merchantId", width: 150, render: (value?: string | null) => <IdText value={value} /> },
    { title: "买家", dataIndex: "buyerId", width: 150, render: (value?: string | null) => <IdText value={value} /> },
    {
      title: "订单状态",
      dataIndex: "orderStatus",
      width: 110,
      render: (value: string) => <StatusTag status={value} labels={ORDER_STATUS_LABELS} />,
    },
    {
      title: "订单金额",
      dataIndex: "orderTotalMinor",
      width: 130,
      align: "right",
      render: (value: MinorValue) => <AmountText value={value} strong />,
    },
    {
      title: "售后状态",
      dataIndex: "status",
      width: 110,
      render: (value: string) => <StatusTag status={value} labels={AFTERSALE_STATUS_LABELS} />,
    },
    { title: "申请原因", dataIndex: "reason", ellipsis: true },
    { title: "申请时间", dataIndex: "createdAt", width: 170, render: (value?: string | null) => formatDateTime(value) },
    {
      title: "裁决信息",
      key: "decision",
      width: 220,
      render: (_value, row) =>
        row.decidedAt ? (
          <Space direction="vertical" size={0}>
            <Typography.Text type="secondary">{formatDateTime(row.decidedAt)}</Typography.Text>
            <Typography.Text type="secondary">裁决人：{row.decidedBy ?? "-"}</Typography.Text>
            {row.decisionNote ? <Typography.Text>理由：{row.decisionNote}</Typography.Text> : null}
          </Space>
        ) : (
          <Typography.Text type="secondary">待裁决</Typography.Text>
        ),
    },
    {
      title: "操作",
      key: "action",
      width: 200,
      fixed: "right",
      render: (_value, row) => (
        <Space size={8}>
          <Button size="small" onClick={() => setDetailOrderNo(row.orderNo)}>
            订单快照
          </Button>
          {row.status === "REQUESTED" && canDecide ? (
            <>
              <Button size="small" type="primary" onClick={() => setPending({ action: "approve", row })}>
                同意
              </Button>
              <Button size="small" danger onClick={() => setPending({ action: "reject", row })}>
                拒绝
              </Button>
            </>
          ) : null}
        </Space>
      ),
    },
  ];

  const total = afterSales.data?.total ?? 0;

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space wrap size={12}>
          <Select
            style={{ width: 160 }}
            value={table.filters.status}
            options={STATUS_OPTIONS}
            onChange={(value: string) => table.setFilters({ status: value })}
          />
          <Button onClick={() => table.reset()}>重置</Button>
          <Typography.Text type="secondary">
            同意/拒绝均需填写理由（5-500 字），理由将随请求提交并写入审计日志。
          </Typography.Text>
        </Space>
      </Card>

      <Card>
        {afterSales.isError ? (
          <ErrorState error={afterSales.error} onRetry={() => void afterSales.refetch()} />
        ) : (
          <Table<AfterSaleAdminView>
            rowKey="id"
            size="middle"
            loading={afterSales.isLoading}
            columns={columns}
            dataSource={afterSales.data?.items ?? []}
            scroll={{ x: 1700 }}
            locale={{ emptyText: <EmptyState description="暂无售后申请" /> }}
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

      <SensitiveActionModal
        open={pending !== null}
        title={pending?.action === "approve" ? "同意售后申请" : "拒绝售后申请"}
        description={
          pending
            ? `售后单 ${pending.row.aftersaleNo} · 订单 ${pending.row.orderNo} · 订单金额 ${formatMinor(pending.row.orderTotalMinor)}`
            : undefined
        }
        confirmText={pending?.action === "approve" ? "确认同意" : "确认拒绝"}
        danger={pending?.action === "reject"}
        loading={decision.isPending}
        onCancel={() => setPending(null)}
        onSubmit={(reason) => {
          if (!pending) return;
          decision.mutate({ aftersaleNo: pending.row.aftersaleNo, action: pending.action, note: reason });
        }}
      />
    </div>
  );
}
