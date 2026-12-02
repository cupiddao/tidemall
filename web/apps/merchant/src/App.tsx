import { useEffect, useState } from "react";
import {
  AppstoreOutlined,
  InboxOutlined,
  PayCircleOutlined,
  SettingOutlined,
  ShoppingCartOutlined,
  ShopOutlined,
  ToolOutlined,
} from "@ant-design/icons";
import { keepPreviousData, useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Drawer,
  Form,
  Input,
  InputNumber,
  Layout,
  Menu,
  Modal,
  Row,
  Select,
  Space,
  Spin,
  Statistic,
  Table,
  Tabs,
  Tag,
  Tooltip,
  Typography,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import { useAccount, useConnect, usePublicClient, useSignMessage, useWriteContract } from "wagmi";
import { PAYMENT_ROUTER_ABI, formatUsdt, shortenAddress } from "@tidemall/shared";
import {
  changePayoutAddress,
  clearToken,
  decideAfterSale,
  getBalance,
  getMine,
  getOrderDetail,
  getOrderShipment,
  getToken,
  listAfterSales,
  listEntries,
  listCategories,
  listOrders,
  listPayoutAddressChanges,
  listPayouts,
  listProducts,
  getProduct,
  loginWithPassword,
  createProduct,
  submitProduct,
  takeOffSale,
  setStock,
  requestNonce,
  requestPayout,
  saveSession,
  MerchantApiError,
  shipOrder,
  submitPayout,
  verifyLogin,
  type AfterSaleView,
  type LedgerEntryView,
  type MerchantView,
  type OrderDetailView,
  type OrderItemView,
  type OrderSummary,
  type PayoutAddressChangeView,
  type PayoutView,
  type ProductSummary,
  type ShipmentView,
  type SkuView,
} from "./lib/api";
import { canEditProductStatus, flattenCategories, productEditBlockedReason } from "./lib/catalog";
import { ProductEditModal } from "./components/ProductEditModal";

const { Header, Sider, Content } = Layout;

const STATUS_COLORS: Record<string, string> = {
  AWAITING_PAYMENT: "default",
  PAID: "orange",
  FULFILLING: "blue",
  SHIPPED: "geekblue",
  COMPLETED: "green",
  AFTER_SALE: "volcano",
  REFUNDING: "volcano",
  REFUNDED: "default",
  CLOSED: "default",
};

/** 与后端 OrderStatus 枚举一一对应；ALL 表示不传 status。 */
const ORDER_STATUS_OPTIONS = [
  { value: "ALL", label: "全部状态" },
  { value: "AWAITING_PAYMENT", label: "待支付（AWAITING_PAYMENT）" },
  { value: "PAID", label: "待发货（PAID）" },
  { value: "FULFILLING", label: "发货中（FULFILLING）" },
  { value: "SHIPPED", label: "已发货（SHIPPED）" },
  { value: "COMPLETED", label: "已完成（COMPLETED）" },
  { value: "AFTER_SALE", label: "售后中（AFTER_SALE）" },
  { value: "REFUNDING", label: "退款中（REFUNDING）" },
  { value: "REFUNDED", label: "已退款（REFUNDED）" },
  { value: "CLOSED", label: "已关闭（CLOSED）" },
];

const STATUS_LABELS: Record<string, string> = {
  AWAITING_PAYMENT: "待支付",
  PAID: "待发货",
  FULFILLING: "发货中",
  SHIPPED: "已发货",
  COMPLETED: "已完成",
  AFTER_SALE: "售后中",
  REFUNDING: "退款中",
  REFUNDED: "已退款",
  CLOSED: "已关闭",
};

interface ShipTarget {
  orderNo: string;
  status: string;
  totalMinor: number;
  itemCount: number;
}

function formatDateTime(value: string | null | undefined): string {
  if (!value) return "-";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? value : date.toLocaleString();
}

function formatAttrs(attrs: Record<string, unknown> | null | undefined): string {
  if (!attrs) return "-";
  const entries = Object.entries(attrs).filter(
    ([, value]) => value !== null && value !== undefined && value !== "",
  );
  if (entries.length === 0) return "-";
  return entries
    .map(([key, value]) => `${key}: ${typeof value === "object" ? JSON.stringify(value) : String(value)}`)
    .join(" / ");
}

function receiverOf(address: OrderDetailView["address"] | null | undefined) {
  return {
    name: typeof address?.receiverName === "string" && address.receiverName ? address.receiverName : "-",
    phone: typeof address?.phone === "string" && address.phone ? address.phone : "-",
    detail: typeof address?.detail === "string" && address.detail ? address.detail : "-",
  };
}

/**
 * 商户 OrderView 当前不含物流字段；若后端后续补充 shipment/shipments，
 * 这里直接复用，否则回退到本次会话内发货接口返回的 ShipmentView。
 */
function shipmentOf(
  detail: OrderDetailView | undefined,
  local: ShipmentView | undefined,
): ShipmentView | null {
  if (local) return local;
  const raw = detail as unknown as Record<string, unknown> | undefined;
  const candidate = raw?.shipment ?? raw?.shipments;
  const value = (Array.isArray(candidate) ? candidate[0] : candidate) as
    | Partial<ShipmentView>
    | undefined;
  if (!value) return null;
  return {
    id: value.id ?? "",
    shipmentNo: value.shipmentNo ?? "",
    orderId: value.orderId ?? "",
    merchantId: value.merchantId ?? "",
    carrier: value.carrier ?? "-",
    trackingNo: value.trackingNo ?? "-",
    status: value.status ?? "-",
    shippedAt: value.shippedAt ?? null,
    deliveredAt: value.deliveredAt ?? null,
  };
}

const PAYOUT_ADDRESS_PATTERN = /^0x[0-9a-f]{40}$/;

/**
 * Java `DateTimeFormatter.ISO_INSTANT` 在毫秒为 0 时不输出 `.000`。
 * 为了与后端逐字节验签保持一致，这里把 `toISOString()` 规范化为 ISO_INSTANT。
 */
function isoInstant(date: Date): string {
  const iso = date.toISOString();
  return iso.endsWith(".000Z") ? `${iso.slice(0, -5)}Z` : iso;
}

/** 与后端 PayoutAddressChangeMessage.build 逐字节一致。 */
function buildPayoutAddressChangeMessage(input: {
  chainId: number;
  merchantId: string;
  oldAddress: string;
  newAddress: string;
  issuedAt: string;
}): string {
  return [
    "TideMall payout address change",
    "domain: tidemall.merchant.payout-address",
    `chainId: ${input.chainId}`,
    `merchantId: ${input.merchantId}`,
    `oldAddress: ${input.oldAddress.toLowerCase()}`,
    `newAddress: ${input.newAddress.toLowerCase()}`,
    `issuedAt: ${input.issuedAt}`,
  ].join("\n");
}

function OrderDetailContent({
  detail,
  remoteShipment,
  fallbackShipment,
  shipmentLoading,
  shipmentError,
}: {
  detail: OrderDetailView;
  remoteShipment?: ShipmentView | null;
  fallbackShipment?: ShipmentView;
  shipmentLoading: boolean;
  shipmentError: string | null;
}) {
  const receiver = receiverOf(detail.address);
  const shipment = remoteShipment ?? fallbackShipment ?? shipmentOf(detail, undefined);
  const itemCount = detail.items.reduce((sum, item) => sum + item.qty, 0);
  const itemColumns: ColumnsType<OrderItemView> = [
    {
      title: "商品",
      render: (_, item) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{item.spuTitle}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {item.skuTitle} · {formatAttrs(item.skuAttrs)}
          </Typography.Text>
        </Space>
      ),
    },
    {
      title: "单价",
      dataIndex: "unitPriceMinor",
      width: 130,
      render: (value: number) => formatUsdt(value),
    },
    { title: "数量", dataIndex: "qty", width: 70 },
    {
      title: "小计",
      dataIndex: "amountMinor",
      width: 130,
      render: (value: number) => formatUsdt(value),
    },
  ];

  return (
    <Space direction="vertical" size={16} style={{ width: "100%" }}>
      <Descriptions title="订单信息" bordered size="small" column={2}>
        <Descriptions.Item label="订单号">{detail.orderNo}</Descriptions.Item>
        <Descriptions.Item label="状态">
          <Tag color={STATUS_COLORS[detail.status]}>
            {STATUS_LABELS[detail.status] ?? detail.status} · {detail.status}
          </Tag>
        </Descriptions.Item>
        <Descriptions.Item label="订单金额">{formatUsdt(detail.totalMinor)}</Descriptions.Item>
        <Descriptions.Item label="商品件数">{itemCount}</Descriptions.Item>
        <Descriptions.Item label="支付截止">{formatDateTime(detail.paymentDeadline)}</Descriptions.Item>
        <Descriptions.Item label="支付时间">
          {detail.paidAt ? formatDateTime(detail.paidAt) : "未支付"}
        </Descriptions.Item>
        <Descriptions.Item label="下单时间">{formatDateTime(detail.createdAt)}</Descriptions.Item>
        <Descriptions.Item label="买家备注">
          {detail.buyerNote?.trim() ? detail.buyerNote : "无"}
        </Descriptions.Item>
      </Descriptions>
      <Descriptions title="收货信息" bordered size="small" column={1}>
        <Descriptions.Item label="收货人">{receiver.name}</Descriptions.Item>
        <Descriptions.Item label="联系电话">{receiver.phone}</Descriptions.Item>
        <Descriptions.Item label="收货地址">{receiver.detail}</Descriptions.Item>
      </Descriptions>
      <Card size="small" title="商品清单">
        <Table<OrderItemView>
          rowKey="id"
          size="small"
          pagination={false}
          columns={itemColumns}
          dataSource={detail.items}
        />
      </Card>
      <Descriptions title="金额明细" bordered size="small" column={2}>
        <Descriptions.Item label="商品小计">{formatUsdt(detail.subtotalMinor)}</Descriptions.Item>
        <Descriptions.Item label="运费">{formatUsdt(detail.shippingMinor)}</Descriptions.Item>
        <Descriptions.Item label="优惠">{formatUsdt(detail.discountMinor)}</Descriptions.Item>
        <Descriptions.Item label="应付总额">{formatUsdt(detail.totalMinor)}</Descriptions.Item>
        <Descriptions.Item label="平台佣金" span={2}>
          {formatUsdt(detail.commissionMinor)}
        </Descriptions.Item>
      </Descriptions>
      <Descriptions title="物流信息" bordered size="small" column={2}>
        {shipment ? (
          <>
            <Descriptions.Item label="承运商">{shipment.carrier || "-"}</Descriptions.Item>
            <Descriptions.Item label="运单号">{shipment.trackingNo || "-"}</Descriptions.Item>
            <Descriptions.Item label="物流状态">
              <Tag>{shipment.status}</Tag>
            </Descriptions.Item>
            <Descriptions.Item label="物流单号">{shipment.shipmentNo || "-"}</Descriptions.Item>
            <Descriptions.Item label="发货时间">
              {formatDateTime(shipment.shippedAt)}
            </Descriptions.Item>
            <Descriptions.Item label="签收时间">
              {shipment.deliveredAt ? formatDateTime(shipment.deliveredAt) : "未签收"}
            </Descriptions.Item>
          </>
        ) : (
          <Descriptions.Item label="物流信息" span={2}>
            {shipmentLoading
              ? "物流信息加载中…"
              : shipmentError
                ? `物流信息查询失败：${shipmentError}`
                : detail.status === "SHIPPED"
                  ? "已发货；未查询到物流单"
                  : "尚未发货"}
          </Descriptions.Item>
        )}
      </Descriptions>
    </Space>
  );
}

function describeWalletError(cause: unknown): string {
  const message = cause instanceof Error ? cause.message : "";
  if (/provider not found|no provider|provider undefined|未检测到浏览器钱包/i.test(message)) {
    return "未检测到浏览器钱包：请安装 MetaMask 等钱包插件，或用手机钱包 App 的 DApp 浏览器打开本页；也可以切换到「账号密码」登录。";
  }
  if (/user rejected|user denied|rejected the request/i.test(message)) return "你取消了签名，可重新登录";
  if (/already pending/i.test(message)) return "钱包中有未完成的请求，请先在钱包内处理";
  if (/network|fetch|timeout|failed to fetch/i.test(message)) return "网络错误，请稍后重试";
  return message || "登录失败";
}

function hasInjectedWallet(): boolean {
  if (typeof window === "undefined") return false;
  const injected = (window as unknown as { ethereum?: { request?: unknown } }).ethereum;
  return Boolean(injected && typeof injected.request === "function");
}

function LoginPanel({ onLogin }: { onLogin: () => void }) {
  const { address, isConnected, chainId } = useAccount();
  const { connectors, connectAsync } = useConnect();
  const { signMessageAsync } = useSignMessage();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [passwordBusy, setPasswordBusy] = useState(false);
  const [passwordError, setPasswordError] = useState<string | null>(null);

  async function login() {
    setBusy(true);
    setError(null);
    try {
      let account = address;
      if (!isConnected) {
        if (!hasInjectedWallet()) {
          throw new Error("未检测到浏览器钱包");
        }
        const connector = connectors[0];
        if (!connector) throw new Error("未检测到浏览器钱包");
        const result = await connectAsync({ connector });
        account = result.accounts[0];
      }
      if (!account) throw new Error("钱包未返回地址");
      const nonce = await requestNonce(account, chainId ?? 97);
      const signature = await signMessageAsync({ message: nonce.message });
      const session = await verifyLogin(account, chainId ?? 97, signature, nonce.nonce);
      saveSession(session);
      onLogin();
    } catch (cause) {
      setError(describeWalletError(cause));
    } finally {
      setBusy(false);
    }
  }

  async function passwordLogin(values: { username: string; password: string }) {
    setPasswordBusy(true);
    setPasswordError(null);
    try {
      const session = await loginWithPassword(values.username.trim(), values.password, "merchant-console");
      saveSession(session);
      onLogin();
    } catch (cause) {
      setPasswordError(cause instanceof Error ? cause.message : "登录失败");
    } finally {
      setPasswordBusy(false);
    }
  }

  return (
    <div style={{ minHeight: "100vh", display: "grid", placeItems: "center", background: "#f5f5f5" }}>
      <Card style={{ width: 420 }} title="潮汐集市 · 商户后台">
        <Typography.Paragraph type="secondary">
          使用商户账号或 owner 钱包登录。
        </Typography.Paragraph>
        <Tabs
          items={[
            {
              key: "wallet",
              label: "钱包登录",
              children: (
                <>
                  <Typography.Paragraph type="secondary">
                    使用商户 owner 钱包签名登录，登录后可发货、处理售后与提现。
                  </Typography.Paragraph>
                  <Button type="primary" block loading={busy} onClick={() => void login()}>
                    {isConnected && address ? `已连接 ${shortenAddress(address)}，签名登录` : "连接钱包并登录"}
                  </Button>
                  {error ? <Alert style={{ marginTop: 16 }} type="error" message={error} showIcon /> : null}
                </>
              ),
            },
            {
              key: "password",
              label: "账号密码",
              children: (
                <Form layout="vertical" requiredMark={false} onFinish={(values) => void passwordLogin(values)}>
                  <Form.Item
                    name="username"
                    label="账号"
                    rules={[{ required: true, whitespace: true, message: "请输入账号" }]}
                  >
                    <Input placeholder="商户账号" autoComplete="username" />
                  </Form.Item>
                  <Form.Item
                    name="password"
                    label="密码"
                    rules={[{ required: true, message: "请输入密码" }]}
                  >
                    <Input.Password placeholder="登录密码" autoComplete="current-password" />
                  </Form.Item>
                  <Button type="primary" block htmlType="submit" loading={passwordBusy}>
                    登录
                  </Button>
                  {passwordError ? (
                    <Alert style={{ marginTop: 16 }} type="error" message={passwordError} showIcon />
                  ) : null}
                </Form>
              ),
            },
          ]}
        />
      </Card>
    </div>
  );
}

function OrdersPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(20);
  const [status, setStatus] = useState("ALL");
  const [orderNoInput, setOrderNoInput] = useState("");
  const [orderNo, setOrderNo] = useState("");
  const [detailOrderNo, setDetailOrderNo] = useState<string | null>(null);
  const [shipTarget, setShipTarget] = useState<ShipTarget | null>(null);
  const [shipments, setShipments] = useState<Record<string, ShipmentView>>({});
  const [form] = Form.useForm<{ carrier: string; trackingNo: string }>();

  const ordersQuery = useQuery({
    queryKey: ["orders", merchant.id, "list", { page, size, status, orderNo }],
    queryFn: () => listOrders(merchant.id, {
      page,
      size,
      status: status === "ALL" ? null : status,
      orderNo: orderNo || null,
    }),
    placeholderData: keepPreviousData,
  });
  const detailQuery = useQuery({
    queryKey: ["orders", merchant.id, "detail", detailOrderNo],
    queryFn: () => getOrderDetail(merchant.id, detailOrderNo!),
    enabled: Boolean(detailOrderNo),
  });
  const shipmentQuery = useQuery({
    queryKey: ["orders", merchant.id, "shipment", detailOrderNo],
    queryFn: () => getOrderShipment(merchant.id, detailOrderNo!),
    enabled: Boolean(detailOrderNo),
  });
  // 发货弹窗同时拉一次详情，避免只看到列表摘要而看不到收货地址/商品/备注。
  const shipDetailQuery = useQuery({
    queryKey: ["orders", merchant.id, "detail", shipTarget?.orderNo],
    queryFn: () => getOrderDetail(merchant.id, shipTarget!.orderNo),
    enabled: Boolean(shipTarget),
  });

  const shipMutation = useMutation({
    mutationFn: (values: { carrier: string; trackingNo: string }) => {
      if (!shipTarget) throw new Error("未选择订单");
      return shipOrder(merchant.id, shipTarget.orderNo, values.carrier, values.trackingNo);
    },
    onSuccess: (shipment) => {
      message.success(`发货成功${shipment?.shipmentNo ? `（${shipment.shipmentNo}）` : ""}`);
      if (shipTarget && shipment) {
        setShipments((prev) => ({ ...prev, [shipTarget.orderNo]: shipment }));
      }
      setShipTarget(null);
      form.resetFields();
      // PAID 筛选下订单发货后会离开当前结果集；切到 SHIPPED，保证刚发货的订单仍可见。
      if (status === "PAID") {
        setStatus("SHIPPED");
        setPage(1);
      }
      void queryClient.invalidateQueries({ queryKey: ["orders", merchant.id] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "发货失败"),
  });

  const columns: ColumnsType<OrderSummary> = [
    {
      title: "订单号",
      dataIndex: "orderNo",
      render: (orderNo: string) => (
        <Button type="link" style={{ padding: 0 }} onClick={() => setDetailOrderNo(orderNo)}>
          {orderNo}
        </Button>
      ),
    },
    {
      title: "金额",
      dataIndex: "totalMinor",
      render: (value: number) => formatUsdt(value),
    },
    { title: "件数", dataIndex: "itemCount", width: 80 },
    {
      title: "状态",
      dataIndex: "status",
      width: 150,
      render: (value: string) => (
        <Tag color={STATUS_COLORS[value]}>
          {STATUS_LABELS[value] ?? value} · {value}
        </Tag>
      ),
    },
    {
      title: "支付截止",
      dataIndex: "paymentDeadline",
      width: 180,
      render: (value: string) => formatDateTime(value),
    },
    {
      title: "下单时间",
      dataIndex: "createdAt",
      width: 180,
      render: (value: string) => formatDateTime(value),
    },
    {
      title: "操作",
      width: 160,
      render: (_, order) => (
        <Space size={8} onClick={(event) => event.stopPropagation()}>
          <Button size="small" onClick={() => setDetailOrderNo(order.orderNo)}>
            详情
          </Button>
          {order.status === "PAID" ? (
            <Button size="small" type="primary" onClick={() => setShipTarget(order)}>
              发货
            </Button>
          ) : null}
        </Space>
      ),
    },
  ];

  const pageItems = ordersQuery.data?.items ?? [];
  const detail = detailQuery.data;
  const shipDetail = shipDetailQuery.data;
  const shipReceiver = receiverOf(shipDetail?.address);
  const detailShipTarget: ShipTarget | null = detail
    ? {
        orderNo: detail.orderNo,
        status: detail.status,
        totalMinor: detail.totalMinor,
        itemCount: detail.items.reduce((sum, item) => sum + item.qty, 0),
      }
    : null;

  return (
    <Card title="订单发货">
      <Space wrap style={{ marginBottom: 12 }}>
        <label htmlFor="order-status-filter" style={{ fontSize: 14 }}>
          订单状态
        </label>
        <Select
          id="order-status-filter"
          style={{ width: 260 }}
          value={status}
          options={ORDER_STATUS_OPTIONS}
          onChange={(value: string) => {
            setStatus(value);
            setPage(1);
          }}
        />
        <Input.Search
          allowClear
          aria-label="订单号搜索"
          placeholder="订单号（服务端模糊搜索）"
          style={{ width: 280 }}
          value={orderNoInput}
          enterButton="搜索"
          onChange={(event) => {
            const value = event.target.value;
            setOrderNoInput(value);
            if (!value) {
              setOrderNo("");
              setPage(1);
            }
          }}
          onSearch={(value) => {
            setOrderNo(value.trim());
            setPage(1);
          }}
        />
        <Button onClick={() => void ordersQuery.refetch()} loading={ordersQuery.isFetching}>
          刷新
        </Button>
        <Typography.Text type="secondary">
          {orderNo
            ? `服务端搜索订单号「${orderNo}」· 每页 ${size} 条`
            : `服务端分页 · 每页 ${size} 条`}
        </Typography.Text>
      </Space>
      <Table<OrderSummary>
        rowKey="id"
        size="middle"
        loading={ordersQuery.isFetching}
        columns={columns}
        dataSource={pageItems}
        locale={{ emptyText: orderNo ? "未找到匹配的订单号" : "暂无订单" }}
        onRow={(order) => ({
          onClick: () => setDetailOrderNo(order.orderNo),
          style: { cursor: "pointer" },
        })}
        pagination={{
          current: ordersQuery.data?.page ?? page,
          pageSize: ordersQuery.data?.size ?? size,
          total: ordersQuery.data?.total ?? 0,
          showSizeChanger: true,
          pageSizeOptions: [10, 20, 50],
          showTotal: (total) => `共 ${total} 条（服务端）`,
          onChange: (nextPage, nextSize) => {
            if (nextSize !== size) {
              setSize(nextSize);
              setPage(1);
            } else {
              setPage(nextPage);
            }
          },
        }}
      />
      <Drawer
        open={Boolean(detailOrderNo)}
        width={760}
        title={`订单详情 · ${detailOrderNo ?? ""}`}
        onClose={() => setDetailOrderNo(null)}
        extra={
          <Space>
            <Button onClick={() => setDetailOrderNo(null)}>关闭</Button>
            {detail?.status === "PAID" && detailShipTarget ? (
              <Button type="primary" onClick={() => setShipTarget(detailShipTarget)}>
                发货
              </Button>
            ) : null}
          </Space>
        }
      >
        {detailQuery.isLoading ? (
          <Spin />
        ) : detailQuery.isError ? (
          <Alert
            type="error"
            showIcon
            message="订单详情加载失败"
            description={detailQuery.error instanceof Error ? detailQuery.error.message : undefined}
          />
        ) : detail ? (
          <OrderDetailContent
            detail={detail}
            remoteShipment={shipmentQuery.data}
            fallbackShipment={shipments[detail.orderNo]}
            shipmentLoading={shipmentQuery.isLoading}
            shipmentError={
              shipmentQuery.error instanceof Error ? shipmentQuery.error.message : null
            }
          />
        ) : null}
      </Drawer>
      <Modal
        open={Boolean(shipTarget)}
        title={`发货 · ${shipTarget?.orderNo ?? ""}`}
        okText="确认发货"
        cancelText="取消"
        confirmLoading={shipMutation.isPending}
        width={640}
        onCancel={() => {
          setShipTarget(null);
          form.resetFields();
        }}
        onOk={() =>
          void form
            .validateFields()
            .then((values) => shipMutation.mutate(values))
            .catch(() => undefined)
        }
      >
        {shipDetailQuery.isLoading ? (
          <Spin />
        ) : shipDetail ? (
          <Descriptions column={1} size="small" bordered style={{ marginBottom: 16 }}>
            <Descriptions.Item label="订单号">{shipDetail.orderNo}</Descriptions.Item>
            <Descriptions.Item label="金额">{formatUsdt(shipDetail.totalMinor)}</Descriptions.Item>
            <Descriptions.Item label="商品">
              {shipDetail.items
                .map((item) => `${item.spuTitle} / ${item.skuTitle} × ${item.qty}`)
                .join("；") || "-"}
            </Descriptions.Item>
            <Descriptions.Item label="收货人">
              {shipReceiver.name} · {shipReceiver.phone}
            </Descriptions.Item>
            <Descriptions.Item label="收货地址">{shipReceiver.detail}</Descriptions.Item>
            <Descriptions.Item label="买家备注">
              {shipDetail.buyerNote?.trim() ? shipDetail.buyerNote : "无"}
            </Descriptions.Item>
          </Descriptions>
        ) : shipDetailQuery.isError ? (
          <Alert
            type="warning"
            showIcon
            style={{ marginBottom: 16 }}
            message="订单摘要加载失败，仍可直接填写物流信息发货"
            description={
              shipDetailQuery.error instanceof Error ? shipDetailQuery.error.message : undefined
            }
          />
        ) : null}
        <Form form={form} layout="vertical">
          <Form.Item name="carrier" label="物流公司" rules={[{ required: true, message: "请填写物流公司" }]}>
            <Input maxLength={64} placeholder="顺丰 / 圆通 / DHL" />
          </Form.Item>
          <Form.Item name="trackingNo" label="物流单号" rules={[{ required: true, message: "请填写物流单号" }]}>
            <Input maxLength={64} placeholder="SF123456789" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  );
}

function AfterSalesPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const [decisionTarget, setDecisionTarget] = useState<AfterSaleView | null>(null);
  const [note, setNote] = useState("");
  const [approve, setApprove] = useState(true);
  const afterSalesQuery = useQuery({
    queryKey: ["aftersales", merchant.id],
    queryFn: () => listAfterSales(merchant.id),
  });
  const decisionMutation = useMutation({
    mutationFn: () => decideAfterSale(merchant.id, decisionTarget!.aftersaleNo, approve, note),
    onSuccess: (result) => {
      message.success(
        approve
          ? `已同意，退款待链上执行（orderKey ${result.refund?.orderKey.slice(0, 12)}…）`
          : "已拒绝售后",
      );
      setDecisionTarget(null);
      setNote("");
      void queryClient.invalidateQueries({ queryKey: ["aftersales", merchant.id] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "处理失败"),
  });

  const columns: ColumnsType<AfterSaleView> = [
    { title: "售后单号", dataIndex: "aftersaleNo" },
    { title: "订单号", dataIndex: "orderNo" },
    { title: "原因", dataIndex: "reason", ellipsis: true },
    {
      title: "状态",
      dataIndex: "status",
      width: 110,
      render: (status: string) => <Tag>{status}</Tag>,
    },
    {
      title: "操作",
      width: 170,
      render: (_, row) =>
        row.status === "REQUESTED" ? (
          <>
            <Button
              type="primary"
              size="small"
              style={{ marginRight: 8 }}
              onClick={() => {
                setApprove(true);
                setDecisionTarget(row);
              }}
            >
              同意
            </Button>
            <Button
              danger
              size="small"
              onClick={() => {
                setApprove(false);
                setDecisionTarget(row);
              }}
            >
              拒绝
            </Button>
          </>
        ) : null,
    },
  ];

  return (
    <Card title="售后处理">
      <Table<AfterSaleView>
        rowKey="id"
        size="middle"
        loading={afterSalesQuery.isLoading}
        columns={columns}
        dataSource={afterSalesQuery.data ?? []}
        pagination={false}
      />
      <Modal
        open={Boolean(decisionTarget)}
        title={`${approve ? "同意" : "拒绝"}售后 · ${decisionTarget?.aftersaleNo ?? ""}`}
        confirmLoading={decisionMutation.isPending}
        onCancel={() => setDecisionTarget(null)}
        onOk={() => decisionMutation.mutate()}
      >
        <Typography.Paragraph type="secondary">
          当前售后原因：{decisionTarget?.reason}
        </Typography.Paragraph>
        {approve ? (
          <Alert
            type="info"
            showIcon
            message="同意后订单进入 REFUNDING，系统生成链上退款指令；需由具备 REFUND_ROLE 的钱包执行 refund(orderKey)。"
          />
        ) : null}
        <Input.TextArea
          style={{ marginTop: 12 }}
          rows={3}
          maxLength={500}
          value={note}
          onChange={(event) => setNote(event.target.value)}
          placeholder="处理备注（可选）"
        />
      </Modal>
    </Card>
  );
}

function ProductsPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editTarget, setEditTarget] = useState<ProductSummary | null>(null);
  const [form] = Form.useForm();
  const categoriesQuery = useQuery({ queryKey: ["categories"], queryFn: listCategories });
  const productsQuery = useQuery({
    queryKey: ["products", merchant.id],
    queryFn: () => listProducts(merchant.id),
  });
  const createMutation = useMutation({
    mutationFn: (values: Record<string, unknown>) => createProduct(merchant.id, {
      categoryId: values.categoryId,
      title: values.title,
      subtitle: values.subtitle,
      description: values.description,
      coverUrl: values.coverUrl,
      attrs: {},
      skus: [{
        id: null,
        skuCode: values.skuCode,
        title: values.skuTitle,
        attrs: {},
        imageUrl: null,
        priceMinor: values.priceMinor,
        originalPriceMinor: values.originalPriceMinor,
        initialStock: values.initialStock,
      }],
    }),
    onSuccess: () => {
      message.success("商品已创建，提交审核后上架");
      setOpen(false);
      form.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["products", merchant.id] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "创建失败"),
  });
  const actionMutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: "submit" | "off" }) =>
      action === "submit" ? submitProduct(merchant.id, id) : takeOffSale(merchant.id, id),
    onSuccess: () => {
      message.success("操作成功");
      void queryClient.invalidateQueries({ queryKey: ["products", merchant.id] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "操作失败"),
  });

  const columns: ColumnsType<ProductSummary> = [
    { title: "商品", dataIndex: "title" },
    { title: "最低价", dataIndex: "minPriceMinor", render: (v: number) => formatUsdt(v) },
    { title: "状态", dataIndex: "status", width: 110, render: (v: string) => <Tag>{v}</Tag> },
    { title: "创建时间", dataIndex: "createdAt", render: (v: string) => new Date(v).toLocaleString() },
    {
      title: "操作",
      width: 300,
      render: (_, row) => {
        const editable = canEditProductStatus(row.status);
        return (
          <>
            <Tooltip title={editable ? "编辑商品信息与 SKU" : productEditBlockedReason(row.status)}>
              <span style={{ marginRight: 8, display: "inline-block" }}>
                <Button size="small" disabled={!editable} onClick={() => setEditTarget(row)}>
                  编辑
                </Button>
              </span>
            </Tooltip>
            {row.status === "DRAFT" || row.status === "REJECTED" ? (
              <Button size="small" type="primary" style={{ marginRight: 8 }}
                onClick={() => actionMutation.mutate({ id: row.id, action: "submit" })}>
                提交审核
              </Button>
            ) : null}
            {row.status === "ON_SALE" ? (
              <Button size="small" danger onClick={() => actionMutation.mutate({ id: row.id, action: "off" })}>
                下架
              </Button>
            ) : null}
          </>
        );
      },
    },
  ];

  return (
    <Card title="商品管理">
      <Button type="primary" style={{ marginBottom: 12 }} onClick={() => setOpen(true)}>新建商品</Button>
      <Table<ProductSummary> rowKey="id" size="middle" loading={productsQuery.isLoading}
        columns={columns} dataSource={productsQuery.data?.items ?? []} pagination={{ pageSize: 20 }} />
      <Modal open={open} title="新建商品" confirmLoading={createMutation.isPending}
        onCancel={() => setOpen(false)}
        onOk={() => void form.validateFields().then((values) => createMutation.mutate(values))} width={640}>
        <Form form={form} layout="vertical">
          <Form.Item name="title" label="商品标题" rules={[{ required: true }]}><Input maxLength={120} /></Form.Item>
          <Form.Item name="subtitle" label="副标题"><Input maxLength={160} /></Form.Item>
          <Form.Item name="categoryId" label="类目" rules={[{ required: true }]}>
            <Select options={flattenCategories(categoriesQuery.data ?? []).map((c) => ({ value: c.id, label: c.name }))} />
          </Form.Item>
          <Form.Item name="coverUrl" label="封面 URL"><Input maxLength={512} /></Form.Item>
          <Form.Item name="description" label="描述"><Input.TextArea rows={2} maxLength={5000} /></Form.Item>
          <Form.Item name="skuCode" label="SKU 编码" rules={[{ required: true }]}><Input maxLength={64} /></Form.Item>
          <Form.Item name="skuTitle" label="SKU 名称" rules={[{ required: true }]}><Input maxLength={120} /></Form.Item>
          <Form.Item name="priceMinor" label="价格（minor，6 位小数）" rules={[{ required: true }]}>
            <InputNumber min={1} style={{ width: "100%" }} placeholder="129900000 = $129.90" />
          </Form.Item>
          <Form.Item name="originalPriceMinor" label="原价（minor）"><InputNumber min={1} style={{ width: "100%" }} /></Form.Item>
          <Form.Item name="initialStock" label="初始库存" initialValue={0}><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
        </Form>
      </Modal>
      <ProductEditModal
        open={Boolean(editTarget)}
        merchantId={merchant.id}
        productId={editTarget?.id ?? null}
        fallbackStatus={editTarget?.status}
        onClose={() => setEditTarget(null)}
      />
    </Card>
  );
}

function StockPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const [target, setTarget] = useState<ProductSummary | null>(null);
  const [values, setValues] = useState<Record<string, number>>({});
  const productsQuery = useQuery({
    queryKey: ["products", merchant.id],
    queryFn: () => listProducts(merchant.id),
  });
  const detailQuery = useQuery({
    queryKey: ["product", merchant.id, target?.id],
    queryFn: () => getProduct(merchant.id, target!.id),
    enabled: Boolean(target),
  });
  const saveMutation = useMutation({
    mutationFn: async () => {
      const skus = detailQuery.data?.skus ?? [];
      for (const sku of skus) {
        const next = values[sku.id];
        if (next !== undefined && next !== sku.available) {
          await setStock(merchant.id, sku.id, next);
        }
      }
    },
    onSuccess: () => {
      message.success("库存已更新");
      setTarget(null);
      setValues({});
      void queryClient.invalidateQueries({ queryKey: ["products", merchant.id] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "更新失败"),
  });

  const columns: ColumnsType<ProductSummary> = [
    { title: "商品", dataIndex: "title" },
    { title: "最低价", dataIndex: "minPriceMinor", render: (v: number) => formatUsdt(v) },
    { title: "状态", dataIndex: "status", width: 110, render: (v: string) => <Tag>{v}</Tag> },
    {
      title: "操作",
      width: 120,
      render: (_, row) => <Button size="small" onClick={() => setTarget(row)}>管理库存</Button>,
    },
  ];

  return (
    <Card title="库存">
      <Table<ProductSummary> rowKey="id" size="middle" loading={productsQuery.isLoading}
        columns={columns} dataSource={productsQuery.data?.items ?? []} pagination={{ pageSize: 20 }} />
      <Modal open={Boolean(target)} title={`库存 · ${target?.title ?? ""}`}
        confirmLoading={saveMutation.isPending} onCancel={() => setTarget(null)}
        onOk={() => saveMutation.mutate()}>
        <Table<SkuView> rowKey="id" size="small" loading={detailQuery.isLoading}
          pagination={false} dataSource={detailQuery.data?.skus ?? []}
          columns={[
            { title: "SKU", dataIndex: "title" },
            { title: "已售/占用", dataIndex: "available" },
            {
              title: "可售库存",
              render: (_, sku) => (
                <InputNumber min={0} value={values[sku.id] ?? sku.available}
                  onChange={(value) => setValues({ ...values, [sku.id]: Number(value ?? 0) })} />
              ),
            },
          ]} />
      </Modal>
    </Card>
  );
}

function SettlementPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const publicClient = usePublicClient();
  const { writeContractAsync } = useWriteContract();
  const [busy, setBusy] = useState(false);
  const balanceQuery = useQuery({
    queryKey: ["balance", merchant.id],
    queryFn: () => getBalance(merchant.id),
  });
  const entriesQuery = useQuery({
    queryKey: ["entries", merchant.id],
    queryFn: () => listEntries(merchant.id),
  });
  const payoutsQuery = useQuery({
    queryKey: ["payouts", merchant.id],
    queryFn: () => listPayouts(merchant.id),
  });

  async function withdraw() {
    const balance = balanceQuery.data;
    if (!balance || balance.withdrawableMinor <= 0) return;
    if (!publicClient) {
      message.error("链上客户端未就绪");
      return;
    }
    setBusy(true);
    try {
      const payout = await requestPayout(merchant.id, balance.withdrawableMinor);
      const hash = await writeContractAsync({
        address: balance.routerAddress as `0x${string}`,
        abi: PAYMENT_ROUTER_ABI,
        functionName: "withdraw",
        args: [balance.payoutAddress as `0x${string}`],
      });
      const receipt = await publicClient.waitForTransactionReceipt({ hash });
      if (receipt.status !== "success") throw new Error("提现交易失败");
      await submitPayout(merchant.id, payout.payoutNo, hash);
      message.success("提现交易已提交，等待 indexer 确认");
      void queryClient.invalidateQueries({ queryKey: ["balance", merchant.id] });
      void queryClient.invalidateQueries({ queryKey: ["payouts", merchant.id] });
      void queryClient.invalidateQueries({ queryKey: ["entries", merchant.id] });
    } catch (cause) {
      message.error(cause instanceof Error ? cause.message : "提现失败");
    } finally {
      setBusy(false);
    }
  }

  const entryColumns: ColumnsType<LedgerEntryView> = [
    { title: "类型", dataIndex: "entryType", width: 120 },
    {
      title: "金额",
      dataIndex: "amountMinor",
      render: (value: number) => formatUsdt(value),
    },
    { title: "状态", dataIndex: "status", width: 120, render: (value: string) => <Tag>{value}</Tag> },
    {
      title: "时间",
      dataIndex: "createdAt",
      render: (value: string) => new Date(value).toLocaleString(),
    },
  ];
  const payoutColumns: ColumnsType<PayoutView> = [
    { title: "批次号", dataIndex: "payoutNo" },
    { title: "金额", dataIndex: "amountMinor", render: (value: number) => formatUsdt(value) },
    { title: "状态", dataIndex: "status", width: 120, render: (value: string) => <Tag>{value}</Tag> },
    { title: "txHash", dataIndex: "txHash", ellipsis: true },
  ];

  const balance = balanceQuery.data;
  return (
    <div style={{ display: "grid", gap: 16 }}>
      <Row gutter={16}>
        <Col span={6}>
          <Card>
            <Statistic title="待结算" value={balance ? formatUsdt(balance.pendingMinor) : "-"} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="可提现" value={balance ? formatUsdt(balance.withdrawableMinor) : "-"} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Statistic title="已提现" value={balance ? formatUsdt(balance.paidOutMinor) : "-"} />
          </Card>
        </Col>
        <Col span={6}>
          <Card>
            <Button
              type="primary"
              block
              size="large"
              loading={busy}
              disabled={!balance || balance.withdrawableMinor <= 0}
              onClick={() => void withdraw()}
            >
              全额提现
            </Button>
            <Typography.Paragraph type="secondary" style={{ marginTop: 10, marginBottom: 0, fontSize: 12 }}>
              收款地址 {balance ? shortenAddress(balance.payoutAddress) : "-"}
            </Typography.Paragraph>
          </Card>
        </Col>
      </Row>
      <Card title="结算账本">
        <Table<LedgerEntryView>
          rowKey="id"
          size="small"
          loading={entriesQuery.isLoading}
          columns={entryColumns}
          dataSource={entriesQuery.data?.items ?? []}
          pagination={{ pageSize: 10 }}
        />
      </Card>
      <Card title="提现批次">
        <Table<PayoutView>
          rowKey="id"
          size="small"
          loading={payoutsQuery.isLoading}
          columns={payoutColumns}
          dataSource={payoutsQuery.data?.items ?? []}
          pagination={false}
        />
      </Card>
    </div>
  );
}

function SettingsPage({ merchant }: { merchant: MerchantView }) {
  const queryClient = useQueryClient();
  const { address, isConnected, chainId } = useAccount();
  const { connectors, connectAsync } = useConnect();
  const { signMessageAsync } = useSignMessage();
  const [open, setOpen] = useState(false);
  const [busy, setBusy] = useState(false);
  const [page, setPage] = useState(1);
  const [form] = Form.useForm<{ newAddress: string }>();
  const historyQuery = useQuery({
    queryKey: ["payout-address-changes", merchant.id, page],
    queryFn: () => listPayoutAddressChanges(merchant.id, page, 10),
  });

  async function submitChange() {
    let values: { newAddress: string };
    try {
      values = await form.validateFields();
    } catch {
      return;
    }
    const newAddress = values.newAddress.trim().toLowerCase();
    setBusy(true);
    try {
      let signer = address;
      let activeChainId = chainId ?? 97;
      if (!isConnected) {
        const connector = connectors[0];
        if (!connector) throw new Error("未检测到浏览器钱包");
        const result = await connectAsync({ connector });
        signer = result.accounts[0];
        activeChainId = result.chainId ?? activeChainId;
      }
      if (!signer) throw new Error("钱包未返回地址");
      // 同一 issuedAt 字符串同时进入签名消息和请求体，后端才能逐字节复算。
      const issuedAt = isoInstant(new Date());
      const signingMessage = buildPayoutAddressChangeMessage({
        chainId: activeChainId,
        merchantId: merchant.id,
        oldAddress: merchant.payoutAddress,
        newAddress,
        issuedAt,
      });
      const signature = await signMessageAsync({ message: signingMessage });
      const updated = await changePayoutAddress(merchant.id, {
        newAddress,
        chainId: activeChainId,
        issuedAt,
        signature,
      });
      queryClient.setQueryData(["mine", getToken()], updated);
      await queryClient.invalidateQueries({ queryKey: ["mine"] });
      await queryClient.invalidateQueries({ queryKey: ["payout-address-changes", merchant.id] });
      setPage(1);
      setOpen(false);
      form.resetFields();
      message.success("收款地址已更新");
    } catch (cause) {
      message.error(cause instanceof Error ? cause.message : "收款地址更新失败");
    } finally {
      setBusy(false);
    }
  }

  const historyColumns: ColumnsType<PayoutAddressChangeView> = [
    {
      title: "变更时间",
      dataIndex: "createdAt",
      width: 190,
      render: (value: string) => formatDateTime(value),
    },
    {
      title: "旧地址 → 新地址",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text delete type="secondary" style={{ fontSize: 12 }}>
            {row.oldAddress}
          </Typography.Text>
          <Typography.Text copyable style={{ fontSize: 12 }}>
            {row.newAddress}
          </Typography.Text>
        </Space>
      ),
    },
  ];

  return (
    <div style={{ display: "grid", gap: 16 }}>
      <Card title="店铺设置">
        <Descriptions column={1} bordered size="small">
          <Descriptions.Item label="商户名称">{merchant.name}</Descriptions.Item>
          <Descriptions.Item label="商户状态">{merchant.status}</Descriptions.Item>
          <Descriptions.Item label="当前收款地址">
            <Typography.Text copyable code>
              {merchant.payoutAddress}
            </Typography.Text>
          </Descriptions.Item>
        </Descriptions>
        <Alert
          style={{ marginTop: 16 }}
          type="warning"
          showIcon
          message="收款地址用于链上结算与提现，变更必须由 owner 钱包签名确认"
          description="签名消息包含域名、chainId、商户 ID、旧地址、新地址与签发时间，用于防止钓鱼和跨环境重放。"
        />
        <Button type="primary" style={{ marginTop: 16 }} onClick={() => setOpen(true)}>
          更换收款地址
        </Button>
      </Card>
      <Card title="收款地址变更记录">
        {historyQuery.isError ? (
          <Alert
            type="error"
            showIcon
            style={{ marginBottom: 12 }}
            message="变更历史加载失败"
            description={historyQuery.error instanceof Error ? historyQuery.error.message : undefined}
          />
        ) : null}
        <Table<PayoutAddressChangeView>
          rowKey="id"
          size="middle"
          loading={historyQuery.isFetching}
          columns={historyColumns}
          dataSource={historyQuery.data?.items ?? []}
          locale={{ emptyText: "暂无变更记录" }}
          pagination={{
            current: historyQuery.data?.page ?? page,
            pageSize: historyQuery.data?.size ?? 10,
            total: historyQuery.data?.total ?? 0,
            onChange: setPage,
            showTotal: (total) => `共 ${total} 条`,
          }}
        />
      </Card>
      <Modal
        open={open}
        title="更换收款地址"
        okText="签名并提交"
        cancelText="取消"
        confirmLoading={busy}
        onCancel={() => {
          if (busy) return;
          setOpen(false);
          form.resetFields();
        }}
        onOk={() => void submitChange()}
      >
        <Alert
          type="warning"
          showIcon
          style={{ marginBottom: 16 }}
          message="请确认新地址由你本人控制"
          description="提交时会用浏览器钱包对包含商户 ID、旧地址、新地址的 EIP-191 消息签名；平台不会保存私钥。"
        />
        <Form form={form} layout="vertical">
          <Form.Item
            name="newAddress"
            label="新收款地址"
            normalize={(value?: string) => (value ?? "").trim().toLowerCase()}
            rules={[
              { required: true, message: "请填写新收款地址" },
              {
                pattern: PAYOUT_ADDRESS_PATTERN,
                message: "地址必须为 0x 开头的 40 位小写十六进制",
              },
              {
                validator: (_, value: string) =>
                  !value || value.toLowerCase() !== merchant.payoutAddress.toLowerCase()
                    ? Promise.resolve()
                    : Promise.reject(new Error("新收款地址不能与当前地址相同")),
              },
            ]}
          >
            <Input placeholder="0x..." maxLength={42} />
          </Form.Item>
          <Form.Item label="当前收款地址" style={{ marginBottom: 0 }}>
            <Typography.Text code>{merchant.payoutAddress}</Typography.Text>
          </Form.Item>
        </Form>
        <Typography.Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0, fontSize: 12 }}>
          {isConnected && address
            ? `签名钱包：${shortenAddress(address)}（后端校验 owner 钱包，不要求与收款地址一致）`
            : "提交时将连接浏览器钱包并请求签名"}
        </Typography.Paragraph>
      </Modal>
    </div>
  );
}

export default function App() {
  const queryClient = useQueryClient();
  const [token, setToken] = useState<string | null>(getToken());
  const [active, setActive] = useState("dashboard");

  useEffect(() => {
    const sync = () => setToken(getToken());
    window.addEventListener("tidemall:merchant", sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener("tidemall:merchant", sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  const mineQuery = useQuery({
    queryKey: ["mine", token],
    queryFn: getMine,
    enabled: Boolean(token),
    retry: false,
  });

  useEffect(() => {
    if (mineQuery.isError && token
        && mineQuery.error instanceof MerchantApiError
        && mineQuery.error.status === 401) {
      clearToken();
    }
  }, [mineQuery.isError, mineQuery.error, token]);

  if (!token || !mineQuery.data) {
    return <LoginPanel onLogin={() => void queryClient.invalidateQueries({ queryKey: ["mine"] })} />;
  }

  const merchant = mineQuery.data;

  if (merchant.status !== "ACTIVE") {
    const pending = merchant.status === "PENDING";
    return (
      <div style={{ minHeight: "100vh", display: "grid", placeItems: "center", background: "#f5f5f5" }}>
        <Card style={{ width: 520 }} title="潮汐集市 · 商户入驻">
          <Alert
            showIcon
            type={pending ? "warning" : "error"}
            message={pending ? "入驻资料审核中" : merchant.status === "REJECTED" ? "入驻申请未通过" : "商户账户已暂停"}
            description={
              pending
                ? "平台审核通过后即可使用商户后台；请不要重复提交。"
                : "请在潮汐集市 App 的“我的 → 申请成为商户”中查看审核意见并重新提交，或联系平台客服。"
            }
          />
          <Descriptions column={1} size="small" style={{ marginTop: 16 }}>
            <Descriptions.Item label="商户名称">{merchant.name}</Descriptions.Item>
            <Descriptions.Item label="商户状态">{merchant.status}</Descriptions.Item>
            <Descriptions.Item label="结算地址">{merchant.payoutAddress}</Descriptions.Item>
            {merchant.reviewNote ? (
              <Descriptions.Item label="审核意见">{merchant.reviewNote}</Descriptions.Item>
            ) : null}
          </Descriptions>
          <Button
            block
            style={{ marginTop: 16 }}
            onClick={() => {
              clearToken();
              setToken(null);
            }}
          >
            退出登录
          </Button>
        </Card>
      </div>
    );
  }

  const title =
    active === "orders"
      ? "订单发货"
      : active === "aftersales"
        ? "售后处理"
        : active === "settlement"
          ? "结算提现"
          : active === "products"
            ? "商品管理"
            : active === "stock"
              ? "库存"
              : active === "settings"
                ? "店铺设置"
                : "工作台";

  return (
    <Layout style={{ minHeight: "100vh" }}>
      <Sider theme="dark" width={216}>
        <div style={{ color: "#fff", fontWeight: 700, padding: "20px 16px", letterSpacing: 2 }}>
          潮汐集市 · 商户
        </div>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[active]}
          onClick={(item) => setActive(item.key)}
          items={[
            { key: "dashboard", icon: <AppstoreOutlined />, label: "工作台" },
            { key: "products", icon: <ShopOutlined />, label: "商品管理" },
            { key: "stock", icon: <InboxOutlined />, label: "库存" },
            { key: "orders", icon: <ShoppingCartOutlined />, label: "订单发货" },
            { key: "aftersales", icon: <ToolOutlined />, label: "售后处理" },
            { key: "settlement", icon: <PayCircleOutlined />, label: "结算提现" },
            { key: "settings", icon: <SettingOutlined />, label: "店铺设置" },
          ]}
        />
      </Sider>
      <Layout>
        <Header
          style={{
            background: "#fff",
            paddingInline: 24,
            display: "flex",
            alignItems: "center",
            justifyContent: "space-between",
          }}
        >
          <Typography.Title level={5} style={{ margin: 0 }}>
            {title}
          </Typography.Title>
          <Typography.Text type="secondary">
            {merchant.name} · {shortenAddress(merchant.payoutAddress)}
          </Typography.Text>
        </Header>
        <Content style={{ padding: 24 }}>
          {active === "orders" ? <OrdersPage merchant={merchant} /> : null}
          {active === "aftersales" ? <AfterSalesPage merchant={merchant} /> : null}
          {active === "settlement" ? <SettlementPage merchant={merchant} /> : null}
          {active === "settings" ? <SettingsPage merchant={merchant} /> : null}
          {active === "dashboard" ? <Dashboard merchant={merchant} /> : null}
          {active === "products" ? <ProductsPage merchant={merchant} /> : null}
          {active === "stock" ? <StockPage merchant={merchant} /> : null}
        </Content>
      </Layout>
    </Layout>
  );
}

function Dashboard({ merchant }: { merchant: MerchantView }) {
  // 用服务端 status=PAID 的 total 统计，避免把“第一页里的 PAID 条数”当成全量。
  const pendingShipQuery = useQuery({
    queryKey: ["orders", merchant.id, "pending-ship"],
    queryFn: () => listOrders(merchant.id, { page: 1, size: 1, status: "PAID" }),
  });
  const aftersalesQuery = useQuery({
    queryKey: ["aftersales", merchant.id],
    queryFn: () => listAfterSales(merchant.id),
  });
  const balanceQuery = useQuery({ queryKey: ["balance", merchant.id], queryFn: () => getBalance(merchant.id) });

  return (
    <Row gutter={16}>
      <Col span={6}>
        <Card>
          <Statistic
            title="待发货"
            value={pendingShipQuery.data?.total ?? "-"}
            valueStyle={{ color: "#ff4d2e" }}
          />
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            服务端统计（status=PAID 全量，非当前页）
          </Typography.Text>
        </Card>
      </Col>
      <Col span={6}>
        <Card>
          <Statistic title="待处理售后" value={aftersalesQuery.data?.length ?? 0} />
        </Card>
      </Col>
      <Col span={6}>
        <Card>
          <Statistic
            title="可提现（USDT）"
            value={balanceQuery.data ? formatUsdt(balanceQuery.data.withdrawableMinor) : "-"}
          />
        </Card>
      </Col>
      <Col span={6}>
        <Card>
          <Statistic title="佣金比例" value={`${(merchant.commissionBps / 100).toFixed(2)}%`} />
        </Card>
      </Col>
      <Col span={24} style={{ marginTop: 16 }}>
        <Card title="商户信息">
          <Descriptions column={2}>
            <Descriptions.Item label="商户名称">{merchant.name}</Descriptions.Item>
            <Descriptions.Item label="状态">{merchant.status}</Descriptions.Item>
            <Descriptions.Item label="结算地址">{merchant.payoutAddress}</Descriptions.Item>
            <Descriptions.Item label="Merchant ID">{merchant.id}</Descriptions.Item>
          </Descriptions>
        </Card>
      </Col>
    </Row>
  );
}
