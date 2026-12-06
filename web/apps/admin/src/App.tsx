import { useEffect, useState } from "react";
import {
  AppstoreOutlined,
  GiftOutlined,
  ShoppingCartOutlined,
  SettingOutlined,
  StarOutlined,
} from "@ant-design/icons";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Button,
  Card,
  Col,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Layout,
  Menu,
  Modal,
  Row,
  Select,
  Space,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import { useAccount, useConnect, useSignMessage } from "wagmi";
import { formatUsdt, shortenAddress } from "@tidemall/shared";
import { SensitiveActionModal } from "./components/SensitiveActionModal";
import {
  clearToken,
  createBanner,
  createCoupon,
  createFlashSale,
  createFloor,
  getToken,
  listBanners,
  listAttributes,
  listCategories,
  revokeSession,
  listCoupons,
  listFlashSales,
  listFloors,
  listMerchants,
  loginWithPassword,
  verifyMfaLogin,
  listReviewProducts,
  decideMerchant,
  getMerchantCommission,
  updateMerchantCommission,
  reviewProduct,
  createCategory,
  updateCategory,
  deleteCategory,
  createAttribute,
  updateAttribute,
  requestNonce,
  saveSession,
  isPasswordChangeRequired,
  verifyLogin,
  type BannerView,
  type AttributeTemplateView,
  type CategoryNode,
  type CouponAdminView,
  type FlashSaleView,
  type FloorView,
  type MerchantView,
  type MerchantCommissionView,
  type ProductSummary,
} from "./lib/api";
import { clearRoles } from "./lib/permission";
import { PointsPage } from "./pages/points/PointsPage";
import { ProductPublishPage } from "./pages/catalog/ProductPublishPage";
import { OrdersPage } from "./pages/orders/OrdersPage";
import { ForcePasswordChange, SystemPage } from "./pages/system/SystemPage";

const { Header, Sider, Content } = Layout;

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
  const [mfaToken, setMfaToken] = useState<string | null>(null);
  const [mfaBusy, setMfaBusy] = useState(false);
  const [mfaError, setMfaError] = useState<string | null>(null);
  const [mfaForm] = Form.useForm();

  function finishLogin(result: Awaited<ReturnType<typeof loginWithPassword>>) {
    if (result.mfaRequired && result.mfaToken) {
      setMfaToken(result.mfaToken);
      return;
    }
    saveSession(result as Parameters<typeof saveSession>[0]);
    onLogin();
  }

  async function submitMfa(values: { code: string }) {
    if (!mfaToken) return;
    setMfaBusy(true);
    setMfaError(null);
    try {
      const session = await verifyMfaLogin(mfaToken, values.code.trim());
      saveSession(session);
      setMfaToken(null);
      mfaForm.resetFields();
      onLogin();
    } catch (cause) {
      setMfaError(cause instanceof Error ? cause.message : "验证失败");
    } finally {
      setMfaBusy(false);
    }
  }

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
      const result = await verifyLogin(account, chainId ?? 97, signature, nonce.nonce);
      finishLogin(result);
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
      const result = await loginWithPassword(values.username.trim(), values.password, "admin-console");
      finishLogin(result);
    } catch (cause) {
      setPasswordError(cause instanceof Error ? cause.message : "登录失败");
    } finally {
      setPasswordBusy(false);
    }
  }

  return (
    <div style={{ minHeight: "100vh", display: "grid", placeItems: "center", background: "#f5f5f5" }}>
      <Card style={{ width: 420 }} title="平台后台">
        <Typography.Paragraph type="secondary">
          使用平台管理员账号或钱包登录。
        </Typography.Paragraph>
        <Tabs
          items={[
            {
              key: "wallet",
              label: "钱包登录",
              children: (
                <>
                  <Typography.Paragraph type="secondary">
                    使用平台管理员钱包签名登录，管理首页 Banner、楼层、秒杀与优惠券。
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
                    <Input placeholder="平台管理员账号" autoComplete="username" />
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

      <Modal
        title="两步验证"
        open={Boolean(mfaToken)}
        onCancel={() => setMfaToken(null)}
        onOk={() => mfaForm.submit()}
        okText="验证"
        confirmLoading={mfaBusy}
        destroyOnHidden
      >
        <Typography.Paragraph type="secondary">
          请输入身份验证器中的 6 位动态验证码，或使用恢复码。
        </Typography.Paragraph>
        <Form form={mfaForm} layout="vertical" onFinish={(values) => void submitMfa(values)}>
          <Form.Item name="code" label="验证码" rules={[{ required: true, message: "请输入验证码" }]}>
            <Input placeholder="6 位动态码 / 恢复码" autoComplete="one-time-code" autoFocus />
          </Form.Item>
        </Form>
        {mfaError ? <Alert type="error" message={mfaError} showIcon /> : null}
      </Modal>
    </div>
  );
}

export function MerchantPage() {
  const queryClient = useQueryClient();
  const [status, setStatus] = useState<string | undefined>();
  const [decision, setDecision] = useState<{ merchant: MerchantView; action: "reject" | "suspend" } | null>(
    null,
  );
  const [commission, setCommission] = useState<MerchantCommissionView | null>(null);
  const [commissionBps, setCommissionBps] = useState(500);
  const merchants = useQuery({
    queryKey: ["admin", "merchants", status ?? "ALL"],
    queryFn: () => listMerchants(status),
  });
  const mutation = useMutation({
    mutationFn: ({
      id,
      action,
      reason,
    }: {
      id: string;
      action: "approve" | "reject" | "suspend" | "resume";
      reason?: string;
    }) => decideMerchant(id, action, reason),
    onSuccess: (_result, variables) => {
      message.success(variables.action === "approve" ? "商户已通过审核" : "操作成功");
      setDecision(null);
      void queryClient.invalidateQueries({ queryKey: ["admin", "merchants"] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "操作失败"),
  });
  const commissionMutation = useMutation({
    mutationFn: () => updateMerchantCommission(commission!.merchant.id, commissionBps),
    onSuccess: () => {
      message.success("商户佣金已更新");
      setCommission(null);
      void queryClient.invalidateQueries({ queryKey: ["admin", "merchants"] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "佣金更新失败"),
  });

  async function openCommission(row: MerchantView) {
    try {
      const info = await getMerchantCommission(row.id);
      setCommission(info);
      setCommissionBps(row.commissionBps);
    } catch (cause) {
      message.error(cause instanceof Error ? cause.message : "加载佣金配置失败");
    }
  }

  const columns: ColumnsType<MerchantView> = [
    { title: "商户", dataIndex: "name" },
    { title: "类型", dataIndex: "type", width: 90 },
    { title: "联系人", dataIndex: "contactName", width: 110, render: (v: string | null) => v || "-" },
    { title: "结算地址", dataIndex: "payoutAddress", ellipsis: true },
    { title: "佣金", dataIndex: "commissionBps", width: 90, render: (v: number) => `${(v / 100).toFixed(2)}%` },
    { title: "状态", dataIndex: "status", width: 110, render: (v: string) => <Tag>{v}</Tag> },
    {
      title: "操作",
      width: 260,
      render: (_, row) => (
        <>
          <Button
            size="small"
            style={{ marginRight: 8 }}
            onClick={() => void openCommission(row)}
          >
            设置佣金
          </Button>
          {row.status === "PENDING" ? (
            <>
              <Button
                size="small"
                type="primary"
                style={{ marginRight: 8 }}
                loading={mutation.isPending}
                onClick={() =>
                  Modal.confirm({
                    title: `通过“${row.name}”的入驻申请？`,
                    content: "通过后商户将获得 MERCHANT_OWNER 角色，可使用同一钱包登录商户后台。",
                    okText: "通过",
                    cancelText: "取消",
                    onOk: () => mutation.mutateAsync({ id: row.id, action: "approve" }),
                  })
                }
              >
                通过
              </Button>
              <Button
                size="small"
                danger
                loading={mutation.isPending}
                onClick={() => setDecision({ merchant: row, action: "reject" })}
              >
                驳回
              </Button>
            </>
          ) : null}
          {row.status === "ACTIVE" ? (
            <Button
              size="small"
              danger
              loading={mutation.isPending}
              onClick={() => setDecision({ merchant: row, action: "suspend" })}
            >
              暂停
            </Button>
          ) : null}
          {row.status === "SUSPENDED" ? (
            <Button
              size="small"
              loading={mutation.isPending}
              onClick={() => mutation.mutate({ id: row.id, action: "resume" })}
            >
              恢复
            </Button>
          ) : null}
        </>
      ),
    },
  ];

  return (
    <Card title="商户审核">
      <Space style={{ marginBottom: 12 }}>
        <Select
          allowClear
          value={status}
          style={{ width: 160 }}
          placeholder="全部状态"
          onChange={(value: string | undefined) => setStatus(value)}
          options={[
            { value: "PENDING", label: "待审核" },
            { value: "ACTIVE", label: "已通过" },
            { value: "SUSPENDED", label: "已暂停" },
            { value: "REJECTED", label: "已驳回" },
          ]}
        />
        <Typography.Text type="secondary">共 {merchants.data?.total ?? 0} 家商户</Typography.Text>
      </Space>
      <Table
        rowKey="id"
        size="middle"
        loading={merchants.isLoading}
        columns={columns}
        dataSource={merchants.data?.items ?? []}
        pagination={{ pageSize: 20 }}
        expandable={{
          expandedRowRender: (row) => (
            <Descriptions size="small" column={2}>
              <Descriptions.Item label="联系人">{row.contactName || "-"}</Descriptions.Item>
              <Descriptions.Item label="联系电话">{row.contactPhone || "-"}</Descriptions.Item>
              <Descriptions.Item label="申请时间">
                {new Date(row.createdAt).toLocaleString()}
              </Descriptions.Item>
              <Descriptions.Item label="审核意见">{row.reviewNote || "-"}</Descriptions.Item>
            </Descriptions>
          ),
        }}
      />

      <Modal
        open={commission !== null}
        title={commission ? `设置“${commission.merchant.name}”的佣金` : "设置商户佣金"}
        confirmLoading={commissionMutation.isPending}
        okButtonProps={{ disabled: !commission?.chainSyncEnabled }}
        okText="保存"
        cancelText="取消"
        onCancel={() => setCommission(null)}
        onOk={() => commissionMutation.mutate()}
      >
        {commission ? (
          <Space direction="vertical" style={{ width: "100%" }}>
            <Typography.Text type="secondary">
              结算地址 {commission.merchant.payoutAddress} · 链 ID {commission.chainId}
            </Typography.Text>
            {commission.chainSyncEnabled ? null : (
              <Alert
                type="warning"
                showIcon
                message="链上费率同步未启用，无法修改佣金"
                description="请配置支付路由的费率管理员私钥与 RPC 地址，确保合约费率与支付意图一致。"
              />
            )}
            <Typography.Text>
              佣金比例：{(commissionBps / 100).toFixed(2)}%（{commissionBps} bps）
            </Typography.Text>
            <InputNumber
              min={0}
              max={1000}
              value={commissionBps}
              onChange={(value) => setCommissionBps(Number(value ?? 0))}
              addonAfter="bps"
              style={{ width: "100%" }}
            />
            <Typography.Text type="secondary">
              修改后只影响新订单；已创建但未支付的支付意图需先完成或过期。
            </Typography.Text>
          </Space>
        ) : null}
      </Modal>

      <SensitiveActionModal
        open={decision !== null}
        title={decision?.action === "suspend" ? "暂停商户" : "驳回入驻申请"}
        description={
          decision
            ? `${decision.action === "suspend" ? "暂停" : "驳回"}“${decision.merchant.name}”，理由会展示给商户并用于重新提交。`
            : undefined
        }
        confirmText={decision?.action === "suspend" ? "确认暂停" : "确认驳回"}
        danger
        loading={mutation.isPending}
        onCancel={() => setDecision(null)}
        onSubmit={(reason) => {
          if (!decision) return;
          mutation.mutate({ id: decision.merchant.id, action: decision.action, reason });
        }}
      />
    </Card>
  );
}

function CategoryPage() {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<CategoryNode | null>(null);
  const [form] = Form.useForm();
  const categories = useQuery({ queryKey: ["admin", "categories"], queryFn: listCategories });

  const refresh = () => {
    setOpen(false);
    setEditing(null);
    form.resetFields();
    void queryClient.invalidateQueries({ queryKey: ["admin", "categories"] });
  };

  const createMutation = useMutation({
    mutationFn: (values: Record<string, unknown>) =>
      createCategory({
        name: values.name,
        parentId: values.parentId || null,
        iconUrl: values.iconUrl || null,
        sort: values.sort ?? 0,
      }),
    onSuccess: () => {
      message.success("类目已创建");
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "创建失败"),
  });

  const updateMutation = useMutation({
    mutationFn: ({ id, values }: { id: string; values: Record<string, unknown> }) =>
      updateCategory(id, {
        name: values.name,
        iconUrl: values.iconUrl || null,
        sort: values.sort ?? 0,
        status: values.status,
      }),
    onSuccess: () => {
      message.success("类目已更新");
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "更新失败"),
  });

  const deleteMutation = useMutation({
    mutationFn: (id: string) => deleteCategory(id),
    onSuccess: () => {
      message.success("类目已删除");
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "删除失败"),
  });

  function openCreate() {
    setEditing(null);
    form.resetFields();
    form.setFieldsValue({ sort: 0, status: "ACTIVE" });
    setOpen(true);
  }

  function openEdit(row: CategoryNode) {
    setEditing(row);
    form.setFieldsValue({
      name: row.name,
      parentId: row.parentId ?? "",
      iconUrl: row.iconUrl ?? "",
      sort: row.sort,
      status: row.status,
    });
    setOpen(true);
  }

  const columns: ColumnsType<CategoryNode> = [
    { title: "名称", dataIndex: "name" },
    { title: "层级", dataIndex: "level", width: 70 },
    { title: "排序", dataIndex: "sort", width: 70 },
    { title: "状态", dataIndex: "status", width: 100, render: (v: string) => <Tag>{v}</Tag> },
    {
      title: "操作",
      width: 150,
      render: (_, row) => (
        <>
          <Button size="small" type="link" onClick={() => openEdit(row)}>
            编辑
          </Button>
          <Button
            size="small"
            type="link"
            danger
            disabled={row.children.length > 0}
            loading={deleteMutation.isPending}
            title={row.children.length > 0 ? "请先删除子类目" : "删除类目"}
            onClick={() =>
              Modal.confirm({
                title: `确认删除类目“${row.name}”？`,
                content: "删除后不可恢复；如果该类目已被商品使用，系统会拒绝删除。",
                okText: "删除",
                okButtonProps: { danger: true },
                cancelText: "取消",
                onOk: () => deleteMutation.mutateAsync(row.id),
              })
            }
          >
            删除
          </Button>
        </>
      ),
    },
  ];

  const saving = createMutation.isPending || updateMutation.isPending;

  return (
    <Card title="类目管理">
      <Button type="primary" style={{ marginBottom: 12 }} onClick={openCreate}>
        新建类目
      </Button>
      <Table
        rowKey="id"
        size="small"
        loading={categories.isLoading}
        columns={columns}
        dataSource={categories.data ?? []}
        pagination={false}
        expandable={{ defaultExpandAllRows: true }}
      />

      <Modal
        open={open}
        title={editing ? "编辑类目" : "新建类目"}
        confirmLoading={saving}
        onCancel={() => {
          setOpen(false);
          setEditing(null);
        }}
        onOk={() =>
          void form.validateFields().then((values) => {
            if (editing) {
              updateMutation.mutate({ id: editing.id, values });
            } else {
              createMutation.mutate(values);
            }
          })
        }
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="名称" rules={[{ required: true, whitespace: true }]}>
            <Input maxLength={64} />
          </Form.Item>
          <Form.Item name="parentId" label="父类目 ID">
            <Input placeholder="留空为一级类目" disabled={Boolean(editing)} />
          </Form.Item>
          <Form.Item name="iconUrl" label="图标 URL">
            <Input maxLength={512} />
          </Form.Item>
          <Form.Item name="sort" label="排序">
            <InputNumber min={0} style={{ width: "100%" }} />
          </Form.Item>
          {editing ? (
            <Form.Item name="status" label="状态">
              <Select options={[{ value: "ACTIVE" }, { value: "DISABLED" }]} />
            </Form.Item>
          ) : null}
        </Form>
      </Modal>
    </Card>
  );
}

function categoryOptions(nodes: CategoryNode[], depth = 0): { value: string; label: string; name: string }[] {
  return nodes.flatMap((node) => [
    { value: node.id, label: `${"— ".repeat(depth)}${node.name}`, name: node.name },
    ...categoryOptions(node.children, depth + 1),
  ]);
}

function AttributePage() {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<AttributeTemplateView | null>(null);
  const [form] = Form.useForm();
  const [keyword, setKeyword] = useState("");
  const [categoryId, setCategoryId] = useState<string | undefined>();
  const [status, setStatus] = useState<string | undefined>("ACTIVE");
  const [page, setPage] = useState(1);
  const filters = { keyword: keyword.trim() || undefined, categoryId, status };
  const attributes = useQuery({
    queryKey: ["admin", "attributes", filters, page],
    queryFn: () => listAttributes({ ...filters, page, size: 20 }),
  });
  const categories = useQuery({ queryKey: ["admin", "categories"], queryFn: listCategories });
  const options = categoryOptions(categories.data ?? []);
  const categoryNames = new Map(options.map((item) => [item.value, item.name]));

  const refresh = () => {
    setOpen(false);
    setEditing(null);
    form.resetFields();
    void queryClient.invalidateQueries({ queryKey: ["admin", "attributes"] });
  };

  const createMutation = useMutation({
    mutationFn: (body: Record<string, unknown>) => createAttribute(body),
    onSuccess: () => {
      message.success("属性模板已创建");
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "创建失败"),
  });

  const updateMutation = useMutation({
    mutationFn: ({ id, body }: { id: string; body: Record<string, unknown> }) => updateAttribute(id, body),
    onSuccess: () => {
      message.success("属性模板已更新");
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "更新失败"),
  });

  function openCreate() {
    setEditing(null);
    form.resetFields();
    form.setFieldsValue({ type: "TEXT", required: false, sort: 0 });
    setOpen(true);
  }

  function openEdit(row: AttributeTemplateView) {
    setEditing(row);
    form.setFieldsValue({
      categoryId: row.categoryId ?? undefined,
      name: row.name,
      type: row.type,
      options: (row.options ?? []).join(","),
      required: row.required,
      sort: row.sort,
    });
    setOpen(true);
  }

  const columns: ColumnsType<AttributeTemplateView> = [
    { title: "名称", dataIndex: "name" },
    {
      title: "类目",
      dataIndex: "categoryId",
      width: 140,
      render: (value: string | null) => (value ? categoryNames.get(value) ?? "未知类目" : "全局"),
    },
    { title: "类型", dataIndex: "type", width: 120 },
    { title: "选项", dataIndex: "options", render: (v: string[]) => (v ?? []).join(" / ") },
    { title: "必填", dataIndex: "required", width: 70, render: (v: boolean) => (v ? "是" : "否") },
    { title: "排序", dataIndex: "sort", width: 70 },
    {
      title: "操作",
      width: 100,
      render: (_, row) => (
        <Button size="small" type="link" onClick={() => openEdit(row)}>
          编辑
        </Button>
      ),
    },
  ];

  const saving = createMutation.isPending || updateMutation.isPending;

  return (
    <Card title="属性模板">
      <Space wrap style={{ marginBottom: 12 }}>
        <Input.Search
          allowClear
          value={keyword}
          placeholder="搜索属性名"
          style={{ width: 220 }}
          onChange={(event) => setKeyword(event.target.value)}
          onSearch={() => {
            setPage(1);
            void attributes.refetch();
          }}
        />
        <Select
          allowClear
          showSearch
          optionFilterProp="label"
          placeholder="全部类目"
          style={{ width: 200 }}
          value={categoryId}
          onChange={(value: string | undefined) => {
            setCategoryId(value);
            setPage(1);
          }}
          options={options.map(({ value, label }) => ({ value, label }))}
        />
        <Select
          allowClear
          placeholder="全部状态"
          style={{ width: 130 }}
          value={status}
          onChange={(value: string | undefined) => {
            setStatus(value);
            setPage(1);
          }}
          options={[
            { value: "ACTIVE", label: "启用" },
            { value: "INACTIVE", label: "停用" },
          ]}
        />
        <Button
          onClick={() => {
            setKeyword("");
            setCategoryId(undefined);
            setStatus(undefined);
            setPage(1);
          }}
        >
          重置
        </Button>
        <Button type="primary" onClick={openCreate}>
          新建属性
        </Button>
        <Typography.Text type="secondary">共 {attributes.data?.total ?? 0} 条</Typography.Text>
      </Space>
      <Table
        rowKey="id"
        size="small"
        loading={attributes.isLoading}
        columns={columns}
        dataSource={attributes.data?.items ?? []}
        pagination={{
          current: page,
          pageSize: 20,
          total: attributes.data?.total ?? 0,
          onChange: setPage,
        }}
      />

      <Modal
        open={open}
        title={editing ? "编辑属性模板" : "新建属性模板"}
        confirmLoading={saving}
        onCancel={() => {
          setOpen(false);
          setEditing(null);
        }}
        onOk={() =>
          void form.validateFields().then((values) => {
            const body = {
              categoryId: values.categoryId || null,
              name: values.name,
              type: values.type,
              options: values.options
                ? String(values.options).split(",").map((v) => v.trim()).filter(Boolean)
                : [],
              required: Boolean(values.required),
              sort: values.sort ?? 0,
            };
            if (editing) {
              updateMutation.mutate({ id: editing.id, body });
            } else {
              createMutation.mutate(body);
            }
          })
        }
      >
        <Form form={form} layout="vertical">
          <Form.Item name="name" label="属性名" rules={[{ required: true, whitespace: true }]}>
            <Input />
          </Form.Item>
          <Form.Item name="categoryId" label="类目">
            <Select
              allowClear
              showSearch
              optionFilterProp="label"
              placeholder="留空表示全局属性"
              options={options.map(({ value, label }) => ({ value, label }))}
            />
          </Form.Item>
          <Form.Item name="type" label="类型" initialValue="TEXT">
            <Select options={[{ value: "TEXT" }, { value: "NUMBER" }, { value: "SELECT" }, { value: "MULTI_SELECT" }]} />
          </Form.Item>
          <Form.Item name="options" label="选项（逗号分隔，SELECT 类型使用）">
            <Input />
          </Form.Item>
          <Form.Item name="required" label="必填" valuePropName="checked">
            <input type="checkbox" />
          </Form.Item>
          <Form.Item name="sort" label="排序" initialValue={0}>
            <InputNumber min={0} style={{ width: "100%" }} />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  );
}

export function ProductReviewPage() {
  const queryClient = useQueryClient();
  const [keyword, setKeyword] = useState("");
  const [merchantId, setMerchantId] = useState<string | undefined>();
  const [categoryId, setCategoryId] = useState<string | undefined>();
  const [status, setStatus] = useState<string | undefined>("PENDING");
  const [page, setPage] = useState(1);
  const filters = {
    keyword: keyword.trim() || undefined,
    merchantId,
    categoryId,
    status,
  };
  const products = useQuery({
    queryKey: ["admin", "products", filters, page],
    queryFn: () => listReviewProducts({ ...filters, page, size: 20 }),
  });
  const merchants = useQuery({ queryKey: ["admin", "merchants", "ALL"], queryFn: () => listMerchants() });
  const categories = useQuery({ queryKey: ["admin", "categories"], queryFn: listCategories });
  const categoryChoices = categoryOptions(categories.data ?? []);
  const merchantNames = new Map((merchants.data?.items ?? []).map((item) => [item.id, item.name]));
  const mutation = useMutation({
    mutationFn: ({ id, action }: { id: string; action: "approve" | "reject" }) => reviewProduct(id, action),
    onSuccess: () => {
      message.success("审核完成");
      void queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "审核失败"),
  });
  const columns: ColumnsType<ProductSummary> = [
    { title: "商品", dataIndex: "title" },
    {
      title: "商户",
      dataIndex: "merchantId",
      ellipsis: true,
      render: (value: string) => merchantNames.get(value) ?? value,
    },
    {
      title: "类目",
      dataIndex: "categoryId",
      width: 140,
      render: (value: string) => categoryChoices.find((item) => item.value === value)?.name ?? "-",
    },
    { title: "最低价", dataIndex: "minPriceMinor", render: (v: number) => formatUsdt(v) },
    { title: "状态", dataIndex: "status", width: 110, render: (v: string) => <Tag>{v}</Tag> },
    {
      title: "操作",
      width: 180,
      render: (_, row) => (
        <>
          <Button size="small" type="primary" style={{ marginRight: 8 }}
            onClick={() => mutation.mutate({ id: row.id, action: "approve" })}>上架</Button>
          <Button size="small" danger onClick={() => mutation.mutate({ id: row.id, action: "reject" })}>驳回</Button>
        </>
      ),
    },
  ];
  return (
    <Card title="商品审核">
      <Space wrap style={{ marginBottom: 12 }}>
        <Input.Search
          allowClear
          value={keyword}
          placeholder="搜索商品标题/副标题"
          style={{ width: 240 }}
          onChange={(event) => setKeyword(event.target.value)}
          onSearch={() => setPage(1)}
        />
        <Select
          allowClear
          showSearch
          optionFilterProp="label"
          placeholder="全部商户"
          style={{ width: 180 }}
          value={merchantId}
          onChange={(value: string | undefined) => {
            setMerchantId(value);
            setPage(1);
          }}
          options={(merchants.data?.items ?? []).map((item) => ({ value: item.id, label: item.name }))}
        />
        <Select
          allowClear
          showSearch
          optionFilterProp="label"
          placeholder="全部类目"
          style={{ width: 180 }}
          value={categoryId}
          onChange={(value: string | undefined) => {
            setCategoryId(value);
            setPage(1);
          }}
          options={categoryChoices.map(({ value, label }) => ({ value, label }))}
        />
        <Select
          allowClear
          placeholder="全部状态"
          style={{ width: 140 }}
          value={status}
          onChange={(value: string | undefined) => {
            setStatus(value);
            setPage(1);
          }}
          options={[
            { value: "PENDING", label: "待审核" },
            { value: "ON_SALE", label: "已上架" },
            { value: "REJECTED", label: "已驳回" },
            { value: "OFF_SALE", label: "已下架" },
            { value: "DRAFT", label: "草稿" },
            { value: "ALL", label: "全部状态" },
          ]}
        />
        <Button
          onClick={() => {
            setKeyword("");
            setMerchantId(undefined);
            setCategoryId(undefined);
            setStatus("ALL");
            setPage(1);
          }}
        >
          重置
        </Button>
        <Typography.Text type="secondary">共 {products.data?.total ?? 0} 个商品</Typography.Text>
      </Space>
      <Table
        rowKey="id"
        size="middle"
        loading={products.isLoading}
        columns={columns}
        dataSource={products.data?.items ?? []}
        pagination={{
          current: page,
          pageSize: 20,
          total: products.data?.total ?? 0,
          onChange: setPage,
        }}
      />
    </Card>
  );
}

export function MarketingPage() {
  const queryClient = useQueryClient();
  const [modal, setModal] = useState<"banner" | "floor" | "flash" | "coupon" | null>(null);
  const [form] = Form.useForm();

  const banners = useQuery({ queryKey: ["marketing", "banners"], queryFn: listBanners });
  const floors = useQuery({ queryKey: ["marketing", "floors"], queryFn: listFloors });
  const flashSales = useQuery({ queryKey: ["marketing", "flash"], queryFn: listFlashSales });
  const coupons = useQuery({ queryKey: ["marketing", "coupons"], queryFn: listCoupons });

  const refresh = () => {
    void queryClient.invalidateQueries({ queryKey: ["marketing"] });
  };
  const createMutation = useMutation({
    mutationFn: async (values: Record<string, unknown>) => {
      if (modal === "banner") return createBanner(values);
      if (modal === "floor") return createFloor(values);
      if (modal === "flash") return createFlashSale(values);
      return createCoupon(values);
    },
    onSuccess: () => {
      message.success("创建成功");
      setModal(null);
      form.resetFields();
      refresh();
    },
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "创建失败"),
  });

  const bannerColumns: ColumnsType<BannerView> = [
    { title: "标题", dataIndex: "title" },
    { title: "图片", dataIndex: "imageUrl", ellipsis: true },
    { title: "跳转", dataIndex: "linkValue" },
    { title: "排序", dataIndex: "sort", width: 80 },
  ];
  const floorColumns: ColumnsType<FloorView> = [
    { title: "编码", dataIndex: "code" },
    { title: "标题", dataIndex: "title" },
    { title: "类型", dataIndex: "floorType" },
    { title: "排序", dataIndex: "sort", width: 80 },
  ];
  const flashColumns: ColumnsType<FlashSaleView> = [
    { title: "场次", dataIndex: "title" },
    { title: "开始", dataIndex: "startsAt", render: (v: string) => new Date(v).toLocaleString() },
    { title: "结束", dataIndex: "endsAt", render: (v: string) => new Date(v).toLocaleString() },
    { title: "商品数", dataIndex: "items", render: (items: FlashSaleView["items"]) => items.length },
  ];
  const couponColumns: ColumnsType<CouponAdminView> = [
    { title: "券码", dataIndex: "code" },
    { title: "名称", dataIndex: "name" },
    {
      title: "优惠",
      dataIndex: "value",
      render: (_: number, row) => (row.type === "PERCENT" ? `${row.value / 100}%` : formatUsdt(row.value)),
    },
    { title: "门槛", dataIndex: "minSpendMinor", render: (v: number) => formatUsdt(v) },
    { title: "领取", dataIndex: "claimed", render: (v: number, row) => `${v}/${row.total}` },
    { title: "状态", dataIndex: "status", render: (v: string) => <Tag>{v}</Tag> },
  ];

  return (
    <>
      <Row gutter={16} style={{ marginBottom: 16 }}>
        <Col span={6}><Card><Statistic title="Banner" value={banners.data?.length ?? 0} /></Card></Col>
        <Col span={6}><Card><Statistic title="首页楼层" value={floors.data?.length ?? 0} /></Card></Col>
        <Col span={6}><Card><Statistic title="秒杀场次" value={flashSales.data?.length ?? 0} /></Card></Col>
        <Col span={6}><Card><Statistic title="优惠券" value={coupons.data?.length ?? 0} /></Card></Col>
      </Row>
      <Card>
        <Tabs
          items={[
            {
              key: "banners",
              label: "Banner",
              children: (
                <>
                  <Button type="primary" onClick={() => setModal("banner")} style={{ marginBottom: 12 }}>
                    新建 Banner
                  </Button>
                  <Table rowKey="id" size="small" columns={bannerColumns} dataSource={banners.data ?? []} />
                </>
              ),
            },
            {
              key: "floors",
              label: "首页楼层",
              children: (
                <>
                  <Button type="primary" onClick={() => setModal("floor")} style={{ marginBottom: 12 }}>
                    新建楼层
                  </Button>
                  <Table rowKey="id" size="small" columns={floorColumns} dataSource={floors.data ?? []} />
                </>
              ),
            },
            {
              key: "flash",
              label: "秒杀场次",
              children: (
                <>
                  <Button type="primary" onClick={() => setModal("flash")} style={{ marginBottom: 12 }}>
                    新建秒杀
                  </Button>
                  <Table rowKey="id" size="small" columns={flashColumns} dataSource={flashSales.data ?? []} />
                </>
              ),
            },
            {
              key: "coupons",
              label: "优惠券",
              children: (
                <>
                  <Button type="primary" onClick={() => setModal("coupon")} style={{ marginBottom: 12 }}>
                    新建优惠券
                  </Button>
                  <Table rowKey="id" size="small" columns={couponColumns} dataSource={coupons.data ?? []} />
                </>
              ),
            },
          ]}
        />
      </Card>

      <Modal
        open={Boolean(modal)}
        title={
          modal === "banner" ? "新建 Banner" : modal === "floor" ? "新建楼层" : modal === "flash" ? "新建秒杀" : "新建优惠券"
        }
        confirmLoading={createMutation.isPending}
        onCancel={() => setModal(null)}
        onOk={() => void form.validateFields().then((values) => createMutation.mutate(normalize(modal, values)))}
        width={620}
      >
        <Form form={form} layout="vertical">
          {modal === "banner" ? (
            <>
              <Form.Item name="title" label="标题" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="imageUrl" label="图片 URL" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="linkType" label="跳转类型" initialValue="SEARCH"><Input /></Form.Item>
              <Form.Item name="linkValue" label="跳转地址"><Input placeholder="/search" /></Form.Item>
              <Form.Item name="sort" label="排序" initialValue={0}><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
            </>
          ) : null}
          {modal === "floor" ? (
            <>
              <Form.Item name="code" label="唯一编码" rules={[{ required: true }]}><Input placeholder="hot" /></Form.Item>
              <Form.Item name="title" label="标题" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="subtitle" label="副标题"><Input /></Form.Item>
              <Form.Item name="floorType" label="类型" initialValue="PRODUCT_GRID"><Input /></Form.Item>
              <Form.Item name="spuIds" label="商品 ID（逗号分隔）" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="sort" label="排序" initialValue={0}><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
            </>
          ) : null}
          {modal === "flash" ? (
            <>
              <Form.Item name="title" label="场次标题" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="startsAt" label="开始时间 (ISO)" rules={[{ required: true }]}><Input placeholder="2026-01-01T00:00:00Z" /></Form.Item>
              <Form.Item name="endsAt" label="结束时间 (ISO)" rules={[{ required: true }]}><Input placeholder="2026-01-02T00:00:00Z" /></Form.Item>
              <Form.Item name="skuId" label="SKU ID" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="salePriceMinor" label="秒杀价（minor）" rules={[{ required: true }]}><InputNumber min={1} style={{ width: "100%" }} /></Form.Item>
              <Form.Item name="stock" label="库存" initialValue={100}><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
            </>
          ) : null}
          {modal === "coupon" ? (
            <>
              <Form.Item name="code" label="券码" rules={[{ required: true }]}><Input placeholder="SAVE10" /></Form.Item>
              <Form.Item name="name" label="名称" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="type" label="类型" initialValue="FIXED"><Select options={[{ value: "FIXED" }, { value: "PERCENT" }]} /></Form.Item>
              <Form.Item name="value" label="面值（FIXED 为 minor，PERCENT 为 bps）" rules={[{ required: true }]}><InputNumber min={1} style={{ width: "100%" }} /></Form.Item>
              <Form.Item name="minSpendMinor" label="门槛（minor）" initialValue={0}><InputNumber min={0} style={{ width: "100%" }} /></Form.Item>
              <Form.Item name="total" label="发放总量" initialValue={100}><InputNumber min={1} style={{ width: "100%" }} /></Form.Item>
              <Form.Item name="perUserLimit" label="每人限领" initialValue={1}><InputNumber min={1} max={10} style={{ width: "100%" }} /></Form.Item>
              <Form.Item name="startsAt" label="开始时间 (ISO)" rules={[{ required: true }]}><Input placeholder="2026-01-01T00:00:00Z" /></Form.Item>
              <Form.Item name="endsAt" label="结束时间 (ISO)" rules={[{ required: true }]}><Input placeholder="2026-01-02T00:00:00Z" /></Form.Item>
            </>
          ) : null}
        </Form>
      </Modal>
    </>
  );
}

function normalize(modal: string | null, values: Record<string, unknown>): Record<string, unknown> {
  if (modal === "floor") {
    const ids = String(values.spuIds ?? "")
      .split(",")
      .map((value) => value.trim())
      .filter(Boolean);
    return { code: values.code, title: values.title, subtitle: values.subtitle, floorType: values.floorType,
      config: { spuIds: ids }, sort: values.sort };
  }
  if (modal === "flash") {
    return { title: values.title, startsAt: values.startsAt, endsAt: values.endsAt,
      items: [{ skuId: values.skuId, salePriceMinor: values.salePriceMinor, stock: values.stock, sort: 0 }] };
  }
  if (modal === "coupon") {
    return { ...values, perUserLimit: values.perUserLimit ?? 1 };
  }
  return values;
}

export default function App() {
  const queryClient = useQueryClient();
  const [token, setToken] = useState<string | null>(getToken());
  const [mustChangePassword, setMustChangePassword] = useState(() => isPasswordChangeRequired());
  const [active, setActive] = useState("points");

  useEffect(() => {
    const sync = () => {
      setToken(getToken());
      setMustChangePassword(isPasswordChangeRequired());
    };
    window.addEventListener("tidemall:admin", sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener("tidemall:admin", sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  useEffect(() => {
    if (!token) return;
    const timer = window.setInterval(() => {
      if (!getToken()) clearToken();
    }, 60_000);
    return () => window.clearInterval(timer);
  }, [token]);

  if (!token) {
    return <LoginPanel onLogin={() => void queryClient.invalidateQueries()} />;
  }

  if (mustChangePassword) {
    return <ForcePasswordChange onDone={() => setMustChangePassword(false)} />;
  }

  return (
    <Layout style={{ minHeight: "100vh" }}>
      <Sider theme="dark" width={208}>
        <div style={{ color: "#fff", fontWeight: 700, padding: "20px 16px", letterSpacing: 2 }}>
          平台后台
        </div>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[active]}
          onClick={(item) => setActive(item.key)}
          items={[
            { key: "dashboard", icon: <AppstoreOutlined />, label: "工作台" },
            { key: "points", icon: <StarOutlined />, label: "积分管理" },
            { key: "products", icon: <GiftOutlined />, label: "商品发布" },
            { key: "orders", icon: <ShoppingCartOutlined />, label: "订单管理" },
            { key: "categories", icon: <AppstoreOutlined />, label: "类目管理" },
            { key: "attributes", icon: <SettingOutlined />, label: "属性模板" },
            { key: "settings", icon: <SettingOutlined />, label: "系统设置" },
          ]}
        />
      </Sider>
      <Layout>
        <Header style={{ background: "#fff", paddingInline: 24, display: "flex", alignItems: "center", justifyContent: "space-between" }}>
          <Typography.Title level={5} style={{ margin: 0 }}>
            {active === "points" ? "积分管理" : active === "products" ? "商品发布" : active === "orders" ? "订单管理" : "平台后台"}
          </Typography.Title>
          <Button size="small" onClick={() => {
            void revokeSession().finally(() => {
              clearToken();
              clearRoles();
              queryClient.clear();
              setToken(null);
            });
          }}>退出登录</Button>
        </Header>
        <Content style={{ padding: 24 }}>
          {active === "points" ? <PointsPage /> : null}
          {active === "categories" ? <CategoryPage /> : null}
          {active === "attributes" ? <AttributePage /> : null}
          {active === "products" ? <ProductPublishPage /> : null}
          {active === "orders" ? <OrdersPage /> : null}
          {active === "settings" ? <SystemPage /> : null}
          {!["points", "products", "orders", "categories", "attributes", "settings"].includes(active) ? (
            <Card>
              <Alert type="info" showIcon message="该模块将在后续迭代接入。"
                description="营销、订单、财务等模块已随 Web3/USDT 移除，后续仅保留积分相关配置。" />
            </Card>
          ) : null}
        </Content>
      </Layout>
    </Layout>
  );
}
