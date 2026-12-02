import { useState } from "react";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { Button, Card, DatePicker, Modal, Space, Table, Tag, Typography, message } from "antd";
import type { ColumnsType } from "antd/es/table";
import { exportReconReports, listReconReports, runRecon, type ReconReportView } from "../../lib/api";
import { formatDateTime, formatMinor, yesterday } from "../../lib/format";
import { useTableQuery } from "../../lib/useTableQuery";
import { usePermission } from "../../lib/permission";
import { EmptyState, ErrorState, errorText } from "../../components/QueryStates";
import { TxLink } from "../../components/Cells";

const INITIAL_FILTERS = { from: "", to: "" };

type ReconFilters = typeof INITIAL_FILTERS;

const DETAIL_LABELS: Record<string, string> = {
  type: "差异类型",
  mismatchType: "差异类型",
  orderNo: "订单号",
  orderId: "订单 ID",
  intentStatus: "支付单状态",
  orderStatus: "订单状态",
  amountMinor: "金额",
  amount: "金额",
  txHash: "关联交易",
  chainId: "链 ID",
  remark: "说明",
};

function isMinorField(key: string): boolean {
  return /minor$/i.test(key) || key === "amount";
}

function detailColumns(details: Record<string, unknown>[], chainId?: number): ColumnsType<Record<string, unknown>> {
  const keys: string[] = [];
  for (const detail of details) {
    for (const key of Object.keys(detail)) {
      if (!keys.includes(key)) keys.push(key);
    }
  }
  return keys.map((key) => ({
    title: DETAIL_LABELS[key] ?? key,
    dataIndex: key,
    render: (value: unknown) => {
      if (key === "txHash") {
        return <TxLink hash={typeof value === "string" ? value : null} chainId={chainId} />;
      }
      if (isMinorField(key) && (typeof value === "number" || typeof value === "string")) {
        return formatMinor(value);
      }
      if (value === null || value === undefined) return "-";
      if (typeof value === "string" || typeof value === "number" || typeof value === "boolean") return String(value);
      return JSON.stringify(value);
    },
  }));
}

function pickDate(value: string | string[]): string {
  return Array.isArray(value) ? value[0] ?? "" : value;
}

export function ReconTab() {
  const queryClient = useQueryClient();
  const table = useTableQuery<ReconFilters>("recon", INITIAL_FILTERS);
  const [runOpen, setRunOpen] = useState(false);
  const [runDate, setRunDate] = useState<string>(() => yesterday());
  const [rangeKey, setRangeKey] = useState(0);
  const [exporting, setExporting] = useState(false);
  const { allowed: canRun } = usePermission("finance:recon-run");

  const reports = useQuery({
    queryKey: ["admin", "finance", "recon", table.page, table.size, table.filters],
    queryFn: () => listReconReports({ ...table.filters, page: table.page, size: table.size }),
    placeholderData: keepPreviousData,
  });

  const runMutation = useMutation({
    mutationFn: () => runRecon(runDate || undefined),
    onSuccess: (report) => {
      message.success(`对账完成：${report.reportDate}，差异 ${report.mismatches} 条`);
      setRunOpen(false);
      void queryClient.invalidateQueries({ queryKey: ["admin", "finance", "recon"] });
    },
    onError: (error) => {
      message.error(errorText(error));
    },
  });

  const columns: ColumnsType<ReconReportView> = [
    { title: "对账日期", dataIndex: "reportDate", width: 130 },
    { title: "链 ID", dataIndex: "chainId", width: 90 },
    { title: "支付单总数", dataIndex: "totalIntents", width: 120, align: "right" },
    { title: "已确认", dataIndex: "confirmedIntents", width: 110, align: "right" },
    {
      title: "差异数",
      dataIndex: "mismatches",
      width: 110,
      align: "right",
      render: (value: number) => <Tag color={value > 0 ? "red" : "green"}>{value}</Tag>,
    },
    { title: "生成时间", dataIndex: "createdAt", width: 180, render: (value?: string | null) => formatDateTime(value) },
  ];

  const total = reports.data?.total ?? 0;

  return (
    <div>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space wrap size={12}>
          <DatePicker.RangePicker
            key={rangeKey}
            style={{ width: 260 }}
            placeholder={["开始日期", "结束日期"]}
            onChange={(_dates, dateStrings) => table.setFilters({ from: dateStrings[0], to: dateStrings[1] })}
          />
          <Button
            onClick={() => {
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
              void exportReconReports(table.filters)
                .then(() => message.success("对账报告已导出"))
                .catch((error) => message.error(errorText(error)))
                .finally(() => setExporting(false));
            }}
          >
            导出 CSV
          </Button>
          {canRun ? (
            <Button type="primary" onClick={() => setRunOpen(true)}>
              立即对账
            </Button>
          ) : null}
        </Space>
      </Card>

      <Card>
        {reports.isError ? (
          <ErrorState error={reports.error} onRetry={() => void reports.refetch()} />
        ) : (
          <Table<ReconReportView>
            rowKey={(row) => `${row.reportDate}-${row.chainId}`}
            size="middle"
            loading={reports.isLoading}
            columns={columns}
            dataSource={reports.data?.items ?? []}
            scroll={{ x: 900 }}
            locale={{ emptyText: <EmptyState description="暂无对账报告" /> }}
            expandable={{
              rowExpandable: (row) => (row.details?.length ?? 0) > 0,
              expandedRowRender: (row) => (
                <Table<Record<string, unknown>>
                  rowKey={(_record, index) => String(index ?? 0)}
                  size="small"
                  pagination={false}
                  columns={detailColumns(row.details ?? [], row.chainId)}
                  dataSource={row.details ?? []}
                  locale={{ emptyText: <EmptyState description="无差异明细" /> }}
                />
              ),
            }}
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

      <Modal
        open={runOpen}
        title="立即对账"
        okText="开始对账"
        cancelText="取消"
        confirmLoading={runMutation.isPending}
        onOk={() => runMutation.mutate()}
        onCancel={() => setRunOpen(false)}
      >
        <Space direction="vertical" size={8} style={{ width: "100%" }}>
          <Typography.Text type="secondary">
            按日生成对账报告，默认对账日期为昨日；同一日期重复执行会覆盖当日报告。
          </Typography.Text>
          <DatePicker
            style={{ width: "100%" }}
            placeholder="选择对账日期（默认昨日）"
            onChange={(_value, dateString) => setRunDate(pickDate(dateString))}
          />
          <Typography.Text>对账日期：{runDate}</Typography.Text>
        </Space>
      </Modal>
    </div>
  );
}
