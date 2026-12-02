import { useQuery } from "@tanstack/react-query";
import { Card, Descriptions, Drawer, Skeleton, Space, Table, Timeline, Typography } from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  getOrderDetail,
  type AdminOrderItem,
  type OrderTimelineEntry,
} from "../../lib/api";
import type { MinorValue } from "../../lib/format";
import { formatDateTime } from "../../lib/format";
import { ORDER_STATUS_LABELS, SHIPMENT_STATUS_LABELS } from "../../lib/status";
import { AmountText, IdText, StatusTag, TxLink } from "../../components/Cells";
import { EmptyState, ErrorState } from "../../components/QueryStates";

export interface OrderDetailDrawerProps {
  orderNo: string | null;
  open: boolean;
  onClose: () => void;
}

const ADDRESS_KEYS = ["name", "receiver", "contact", "phone", "mobile", "province", "city", "district", "detail", "address"];

function describeAddress(address?: Record<string, unknown> | null): string {
  if (!address) return "-";
  const parts: string[] = [];
  for (const key of ADDRESS_KEYS) {
    const value = address[key];
    if (typeof value === "string" && value.trim()) parts.push(value.trim());
  }
  if (parts.length === 0) {
    for (const value of Object.values(address)) {
      if (typeof value === "string" && value.trim()) parts.push(value.trim());
    }
  }
  return parts.length > 0 ? parts.join(" · ") : JSON.stringify(address);
}

const itemColumns: ColumnsType<AdminOrderItem> = [
  { title: "商品", dataIndex: "spuTitle", render: (value?: string) => value ?? "-" },
  { title: "规格", dataIndex: "skuTitle", render: (value?: string | null) => value ?? "-" },
  {
    title: "单价",
    dataIndex: "unitPriceMinor",
    align: "right",
    width: 110,
    render: (value: MinorValue) => <AmountText value={value} />,
  },
  {
    title: "数量",
    dataIndex: "qty",
    align: "right",
    width: 80,
    render: (value?: number) => value ?? "-",
  },
  {
    title: "小计",
    dataIndex: "amountMinor",
    align: "right",
    width: 120,
    render: (value: MinorValue) => <AmountText value={value} />,
  },
];

function timelineItem(entry: OrderTimelineEntry, index: number) {
  return {
    key: `${entry.createdAt}-${index}`,
    color: index === 0 ? "blue" : "gray",
    children: (
      <Space direction="vertical" size={2}>
        <Space size={6} wrap>
          <StatusTag status={entry.fromStatus} labels={ORDER_STATUS_LABELS} />
          <Typography.Text type="secondary">→</Typography.Text>
          <StatusTag status={entry.toStatus} labels={ORDER_STATUS_LABELS} />
          <Typography.Text type="secondary">{formatDateTime(entry.createdAt)}</Typography.Text>
        </Space>
        {entry.actor ? <Typography.Text type="secondary">操作人：{entry.actor}</Typography.Text> : null}
        {entry.reason ? <Typography.Text>理由：{entry.reason}</Typography.Text> : null}
      </Space>
    ),
  };
}

export function OrderDetailDrawer({ orderNo, open, onClose }: OrderDetailDrawerProps) {
  const detail = useQuery({
    queryKey: ["admin", "order", orderNo],
    queryFn: () => getOrderDetail(orderNo ?? ""),
    enabled: open && Boolean(orderNo),
  });

  const order = detail.data?.order;
  const payment = detail.data?.payment ?? null;
  const shipment = detail.data?.shipment ?? null;
  const timeline = detail.data?.timeline ?? [];

  return (
    <Drawer
      open={open}
      onClose={onClose}
      width={820}
      title={orderNo ? `订单详情 · ${orderNo}` : "订单详情"}
      styles={{ body: { paddingTop: 16 } }}
    >
      {detail.isLoading ? <Skeleton active paragraph={{ rows: 12 }} /> : null}
      {detail.isError ? <ErrorState error={detail.error} onRetry={() => void detail.refetch()} /> : null}
      {order ? (
        <Space direction="vertical" size={16} style={{ width: "100%" }}>
          <Descriptions
            size="small"
            column={2}
            bordered
            title="订单信息"
            items={[
              { key: "orderNo", label: "订单号", children: <IdText value={order.orderNo} /> },
              { key: "status", label: "订单状态", children: <StatusTag status={order.status} labels={ORDER_STATUS_LABELS} /> },
              { key: "buyerId", label: "买家", children: <IdText value={order.buyerId} /> },
              { key: "merchantId", label: "商户", children: <IdText value={order.merchantId} /> },
              { key: "currency", label: "币种", children: order.currency ?? "-" },
              { key: "createdAt", label: "下单时间", children: formatDateTime(order.createdAt) },
              { key: "paymentDeadline", label: "支付截止", children: formatDateTime(order.paymentDeadline) },
              { key: "paidAt", label: "支付时间", children: formatDateTime(order.paidAt) },
              { key: "completedAt", label: "完成时间", children: formatDateTime(order.completedAt) },
              { key: "buyerNote", label: "买家备注", children: order.buyerNote ?? "-" },
            ]}
          />

          <Descriptions
            size="small"
            column={2}
            bordered
            title="金额明细"
            items={[
              { key: "subtotal", label: "商品小计", children: <AmountText value={order.subtotalMinor} /> },
              { key: "shipping", label: "运费", children: <AmountText value={order.shippingMinor} /> },
              { key: "discount", label: "优惠", children: <AmountText value={order.discountMinor} /> },
              { key: "total", label: "订单总额", children: <AmountText value={order.totalMinor} strong /> },
              { key: "commission", label: "平台佣金", children: <AmountText value={order.commissionMinor} /> },
            ]}
          />

          <Descriptions
            size="small"
            column={1}
            bordered
            title="收货地址"
            items={[{ key: "address", label: "地址", children: describeAddress(order.address) }]}
          />

          <Card size="small" title="商品清单">
            <Table<AdminOrderItem>
              rowKey={(row, index) => row.id ?? `${row.skuId ?? row.spuId ?? "item"}-${index ?? 0}`}
              size="small"
              columns={itemColumns}
              dataSource={order.items ?? []}
              pagination={false}
              locale={{ emptyText: <EmptyState description="暂无商品明细" /> }}
            />
          </Card>

          <Card size="small" title="支付信息">
            {payment ? (
              <Descriptions
                size="small"
                column={2}
                bordered
                items={[
                  { key: "status", label: "支付状态", children: <StatusTag status={payment.status} /> },
                  { key: "amount", label: "支付金额", children: <AmountText value={payment.amountMinor} strong /> },
                  { key: "chainId", label: "链 ID", children: payment.chainId ?? "-" },
                  {
                    key: "confirmations",
                    label: "确认数",
                    children:
                      payment.confirmations === null || payment.confirmations === undefined
                        ? "-"
                        : `${payment.confirmations}/${payment.requiredConfirmations ?? "-"}`,
                  },
                  { key: "txHash", label: "支付交易", children: <TxLink hash={payment.txHash} chainId={payment.chainId} /> },
                  { key: "expiresAt", label: "过期时间", children: formatDateTime(payment.expiresAt) },
                  { key: "confirmedAt", label: "确认时间", children: formatDateTime(payment.confirmedAt) },
                  { key: "orderKey", label: "链上订单键", children: <Typography.Text copyable>{payment.orderKey ?? "-"}</Typography.Text> },
                ]}
              />
            ) : (
              <EmptyState description="暂无支付记录" />
            )}
          </Card>

          <Card size="small" title="物流信息">
            {shipment ? (
              <Descriptions
                size="small"
                column={2}
                bordered
                items={[
                  { key: "carrier", label: "承运商", children: shipment.carrier ?? "-" },
                  { key: "trackingNo", label: "运单号", children: shipment.trackingNo ?? "-" },
                  { key: "status", label: "物流状态", children: <StatusTag status={shipment.status} labels={SHIPMENT_STATUS_LABELS} /> },
                  { key: "shippedAt", label: "发货时间", children: formatDateTime(shipment.shippedAt) },
                  { key: "deliveredAt", label: "签收时间", children: formatDateTime(shipment.deliveredAt) },
                ]}
              />
            ) : (
              <EmptyState description="暂无物流信息" />
            )}
          </Card>

          <Card size="small" title="状态时间线">
            {timeline.length > 0 ? (
              <Timeline items={timeline.map(timelineItem)} />
            ) : (
              <EmptyState description="暂无状态变更记录" />
            )}
          </Card>
        </Space>
      ) : null}
    </Drawer>
  );
}
