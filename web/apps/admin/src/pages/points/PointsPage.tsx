import { useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Button,
  Card,
  Col,
  DatePicker,
  Descriptions,
  Form,
  Input,
  InputNumber,
  Modal,
  Popconfirm,
  Row,
  Segmented,
  Select,
  Space,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
  Upload,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  changePointsProductStatus,
  createPointsProduct,
  findPointsAccount,
  grantPoints,
  listPointsLedger,
  listPointsGrants,
  exportPointsGrants,
  listPointsProducts,
  uploadPointsCover,
  listPointsRedemptions,
  listPointsYields,
  exportPointsYields,
  exportPointsRedemptions,
  getPointsTeamSummary,
  listPointsTeamMembers,
  getPointsYieldSettings,
  updatePointsYieldSettings,
  deletePointsProduct,
  updatePointsProduct,
  type PointsAccountView,
  type PointsGrantAdminView,
  type PointsLedgerView,
  type PointsProductView,
  type PointsRedemptionAdminView,
  type PointsRedemptionQuery,
  type PointsYieldAdminView,
  type PointsYieldQuery,
  type PointsTeamMember,
} from "../../lib/api";

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function statusTag(status: string) {
  return status === "ACTIVE" ? <Tag color="green">上架中</Tag> : <Tag>已下架</Tag>;
}

const COVER_MAX_BYTES = 2 * 1024 * 1024;
const COVER_TYPES = ["image/png", "image/jpeg", "image/webp", "image/gif"];

function ProductFormModal({
  open,
  product,
  onClose,
}: {
  open: boolean;
  product: PointsProductView | null;
  onClose: () => void;
}) {
  const queryClient = useQueryClient();
  const [form] = Form.useForm();
  const editing = Boolean(product);
  // 历史数据可能仍是 base64 data URL（早期方案），编辑时保留原值但不再显示在输入框里。
  const legacyCover = product?.coverUrl?.startsWith("data:") ? product.coverUrl : null;
  const initialCover = product?.coverUrl ?? "/icons/icon.svg";
  const [uploadingCover, setUploadingCover] = useState(false);
  const [uploadedCoverUrl, setUploadedCoverUrl] = useState<string | null>(null);
  const [coverPreview, setCoverPreview] = useState<string | null>(initialCover);

  async function handleCover(file: File): Promise<boolean> {
    if (!COVER_TYPES.includes(file.type)) {
      message.error("仅支持 PNG / JPEG / WebP / GIF 图片");
      return false;
    }
    if (file.size > COVER_MAX_BYTES) {
      message.error("图片不能超过 2MB");
      return false;
    }
    setUploadingCover(true);
    try {
      const stored = await uploadPointsCover(file);
      setUploadedCoverUrl(stored.url);
      setCoverPreview(stored.url);
      form.setFieldsValue({ coverUrl: stored.url });
      message.success("图片已上传到对象存储");
    } catch (error) {
      message.error(error instanceof Error ? error.message : "图片上传失败");
    } finally {
      setUploadingCover(false);
    }
    return false;
  }

  function resetCover() {
    setUploadedCoverUrl(null);
    setCoverPreview(initialCover);
    form.setFieldsValue({ coverUrl: legacyCover ? undefined : initialCover });
  }
  const mutation = useMutation({
    mutationFn: (values: Record<string, unknown>) =>
      product ? updatePointsProduct(product.id, values) : createPointsProduct(values),
    onSuccess: (saved) => {
      message.success(editing ? `积分商品「${saved.title}」已保存` : `积分商品「${saved.title}」已发布`);
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "products"] });
      form.resetFields();
      onClose();
    },
    onError: (error) => {
      message.error(error instanceof Error ? error.message : editing ? "保存失败" : "发布失败");
    },
  });

  return (
    <Modal
      title={editing ? "编辑积分商品" : "发布积分商品"}
      open={open}
      onCancel={onClose}
      okText={editing ? "保存" : "发布"}
      confirmLoading={mutation.isPending}
      onOk={() => form.submit()}
      destroyOnHidden
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={
          product
            ? {
                title: product.title,
                subtitle: product.subtitle ?? undefined,
                coverUrl: product.coverUrl.startsWith("data:") ? undefined : product.coverUrl,
                pointsPrice: product.pointsPrice,
                stock: product.stock,
                perUserLimit: product.perUserLimit,
                sort: product.sort,
              }
            : { coverUrl: "/icons/icon.svg", perUserLimit: 1, sort: 0, stock: 100 }
        }
        onFinish={(values) => {
          const coverUrl = String(values.coverUrl ?? legacyCover ?? "").trim();
          if (!coverUrl) {
            message.error("请上传封面图片或填写图片地址");
            return;
          }
          mutation.mutate({ ...values, coverUrl });
        }}
      >
        <Form.Item name="title" label="商品名称" rules={[{ required: true, max: 120 }]}>
          <Input placeholder="例如：Sonic 降噪耳机 兑换券" />
        </Form.Item>
        <Form.Item name="subtitle" label="副标题" rules={[{ max: 200 }]}>
          <Input placeholder="选填，例如：限量 100 份" />
        </Form.Item>
        <Form.Item label="封面图片">
          <Space direction="vertical" size={8}>
            {coverPreview ? (
              <img
                src={coverPreview}
                alt="封面预览"
                style={{ height: 96, width: 128, objectFit: "cover", borderRadius: 8, border: "1px solid #f0f0f0" }}
              />
            ) : null}
            <Space>
              <Upload
                accept={COVER_TYPES.join(",")}
                showUploadList={false}
                beforeUpload={(file) => void handleCover(file)}
              >
                <Button loading={uploadingCover}>{uploadedCoverUrl ? "重新上传图片" : "上传图片（≤2MB）"}</Button>
              </Upload>
              {uploadedCoverUrl ? (
                <Button type="link" onClick={resetCover}>
                  取消上传
                </Button>
              ) : null}
            </Space>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              图片上传到 MinIO 对象存储，商品只保存返回的 URL（旧的 base64 封面会保留兼容）。
            </Typography.Text>
            {legacyCover && !uploadedCoverUrl ? (
              <Typography.Text type="warning" style={{ fontSize: 12 }}>
                当前为历史 base64 封面，建议重新上传到对象存储。
              </Typography.Text>
            ) : null}
          </Space>
        </Form.Item>
        <Form.Item
          name="coverUrl"
          label="图片地址"
          rules={[{ max: 400_000 }]}
          extra="上传成功后自动填入；也可手动填写外链或 /icons/icon.svg"
        >
          <Input placeholder="/icons/icon.svg 或 https://..." />
        </Form.Item>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="pointsPrice" label="所需积分" rules={[{ required: true, type: "number", min: 1 }]}>
              <InputNumber min={1} style={{ width: "100%" }} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item
              name="stock"
              label="库存"
              rules={[{ required: true, type: "number", min: 0 }]}
              extra={product && product.exchanged > 0 ? `已兑 ${product.exchanged} 份，库存不能低于该值` : undefined}
            >
              <InputNumber min={0} style={{ width: "100%" }} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="perUserLimit" label="每人限兑" rules={[{ required: true, type: "number", min: 1 }]}>
              <InputNumber min={1} style={{ width: "100%" }} />
            </Form.Item>
          </Col>
        </Row>
        <Form.Item name="sort" label="排序（越小越靠前）">
          <InputNumber min={0} style={{ width: "100%" }} />
        </Form.Item>
      </Form>
    </Modal>
  );
}

function ProductsTab() {
  const queryClient = useQueryClient();
  const [modal, setModal] = useState<{ product: PointsProductView | null } | null>(null);
  const productsQuery = useQuery({
    queryKey: ["admin", "points", "products"],
    queryFn: listPointsProducts,
  });
  const statusMutation = useMutation({
    mutationFn: ({ id, status }: { id: string; status: string }) =>
      changePointsProductStatus(id, status),
    onSuccess: (product) => {
      message.success(`${product.title} 已${product.status === "ACTIVE" ? "上架" : "下架"}`);
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "products"] });
    },
    onError: (error) => {
      message.error(error instanceof Error ? error.message : "操作失败");
    },
  });
  const deleteMutation = useMutation({
    mutationFn: deletePointsProduct,
    onSuccess: () => {
      message.success("已删除（逻辑删除，数据库保留记录）");
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "products"] });
    },
    onError: (error) => {
      message.error(error instanceof Error ? error.message : "删除失败");
    },
  });

  const columns: ColumnsType<PointsProductView> = [
    {
      title: "商品",
      dataIndex: "title",
      render: (_: string, row) => (
        <Space size={10}>
          <img
            src={row.coverUrl}
            alt={row.title}
            style={{ width: 44, height: 44, objectFit: "cover", borderRadius: 8, border: "1px solid #f0f0f0" }}
          />
          <Space direction="vertical" size={0}>
            <Typography.Text strong>{row.title}</Typography.Text>
            <Typography.Text type="secondary" style={{ fontSize: 12 }}>
              {row.subtitle ?? "-"}
            </Typography.Text>
          </Space>
        </Space>
      ),
    },
    {
      title: "所需积分",
      dataIndex: "pointsPrice",
      width: 120,
      render: (value: number) => <Typography.Text strong>{formatPoints(value)}</Typography.Text>,
    },
    {
      title: "库存 / 已兑",
      width: 140,
      render: (_, row) => `${row.stock} / ${row.exchanged}`,
    },
    { title: "每人限兑", dataIndex: "perUserLimit", width: 100 },
    { title: "状态", dataIndex: "status", width: 100, render: statusTag },
    {
      title: "操作",
      width: 240,
      render: (_, row) => (
        <Space size={8}>
          <Button size="small" onClick={() => setModal({ product: row })}>
            编辑
          </Button>
          <Button
            size="small"
            loading={statusMutation.isPending && statusMutation.variables?.id === row.id}
            disabled={statusMutation.isPending}
            onClick={() =>
              statusMutation.mutate({ id: row.id, status: row.status === "ACTIVE" ? "INACTIVE" : "ACTIVE" })
            }
          >
            {row.status === "ACTIVE" ? "下架" : "上架"}
          </Button>
          <Popconfirm
            title="逻辑删除该积分商品？"
            description="前台将不再展示且不可兑换，数据库记录保留（不做物理删除）。"
            okText="删除"
            cancelText="取消"
            onConfirm={() => deleteMutation.mutate(row.id)}
          >
            <Button size="small" danger loading={deleteMutation.isPending}>
              删除
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Card
      title="积分商品"
      extra={
        <Button type="primary" onClick={() => setModal({ product: null })}>
          发布积分商品
        </Button>
      }
    >
      <Table
        rowKey="id"
        size="middle"
        loading={productsQuery.isLoading}
        dataSource={productsQuery.data ?? []}
        columns={columns}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
      />
      <ProductFormModal
        key={modal?.product?.id ?? "new"}
        open={modal !== null}
        product={modal?.product ?? null}
        onClose={() => setModal(null)}
      />
    </Card>
  );
}

function pointsAccountLabel(account: PointsAccountView): string {
  if (account.nickname) return account.nickname;
  if (account.wallet) return account.wallet;
  return `用户 ${account.userId.slice(0, 8)}`;
}

function GrantTab() {
  const queryClient = useQueryClient();
  const [mode, setMode] = useState<"id" | "account">("id");
  const [identifier, setIdentifier] = useState("");
  const [resolved, setResolved] = useState<string | null>(null);
  const [grantForm] = Form.useForm();
  const [grantKeyword, setGrantKeyword] = useState("");
  const [grantRange, setGrantRange] = useState<{ from: string; to: string } | null>(null);
  const [grantRangeKey, setGrantRangeKey] = useState(0);
  const [grantFilters, setGrantFilters] = useState<{
    keyword?: string;
    createdFrom?: string;
    createdTo?: string;
  }>({});
  const [grantPage, setGrantPage] = useState(1);
  const [grantSize, setGrantSize] = useState(10);

  const identifierValue = resolved ? resolved.slice(resolved.indexOf(":") + 1) : null;
  const accountQuery = useQuery({
    queryKey: ["admin", "points", "account", resolved],
    queryFn: () => findPointsAccount(identifierValue as string),
    enabled: Boolean(identifierValue),
    retry: false,
  });
  const account = accountQuery.data;
  const ledgerQuery = useQuery({
    queryKey: ["admin", "points", "ledger", account?.userId],
    queryFn: () => listPointsLedger(account!.userId),
    enabled: Boolean(account?.userId),
  });
  const grantsQuery = useQuery({
    queryKey: ["admin", "points", "grants", grantFilters, grantPage, grantSize],
    queryFn: () => listPointsGrants({ ...grantFilters, page: grantPage, size: grantSize }),
  });
  const grantMutation = useMutation({
    mutationFn: grantPoints,
    onSuccess: (updated) => {
      message.success(`已向 ${pointsAccountLabel(updated)} 发放积分，当前余额 ${formatPoints(updated.balance)}`);
      grantForm.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "account"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "ledger"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "grants"] });
    },
    onError: (error) => {
      message.error(error instanceof Error ? error.message : "发放失败");
    },
  });

  const ledgerColumns: ColumnsType<PointsLedgerView> = [
    { title: "类型", dataIndex: "type", width: 100 },
    {
      title: "变动",
      dataIndex: "delta",
      width: 110,
      render: (value: number) => (
        <Typography.Text type={value > 0 ? "success" : "danger"}>
          {value > 0 ? `+${formatPoints(value)}` : formatPoints(value)}
        </Typography.Text>
      ),
    },
    { title: "变动后余额", dataIndex: "balanceAfter", width: 120, render: formatPoints },
    { title: "备注", dataIndex: "remark" },
    {
      title: "时间",
      dataIndex: "createdAt",
      width: 190,
      render: (value: string) => new Date(value).toLocaleString("zh-CN"),
    },
  ];

  const grantColumns: ColumnsType<PointsGrantAdminView> = [
    {
      title: "用户",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.nickname ?? row.loginName ?? "用户"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.userNo ? `ID ${row.userNo} · ` : ""}{row.loginName ?? row.wallet ?? row.userId.slice(0, 8)}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "钱包地址", dataIndex: "wallet", width: 190, render: (value: string | null) => value ?? "-" },
    {
      title: "发放积分",
      dataIndex: "points",
      width: 110,
      render: (value: number) => <Typography.Text type="success">+{formatPoints(value)}</Typography.Text>,
    },
    { title: "发放后余额", dataIndex: "balanceAfter", width: 120, render: formatPoints },
    { title: "备注", dataIndex: "remark", render: (value: string | null) => value ?? "-" },
    {
      title: "发放时间",
      dataIndex: "createdAt",
      width: 190,
      render: (value: string) => new Date(value).toLocaleString("zh-CN"),
    },
  ];

  function applyGrantFilters() {
    setGrantPage(1);
    setGrantFilters({
      keyword: grantKeyword.trim() || undefined,
      createdFrom: grantRange?.from,
      createdTo: grantRange?.to,
    });
  }

  async function exportGrants() {
    try {
      await exportPointsGrants(grantFilters);
    } catch (error) {
      message.error(error instanceof Error ? error.message : "导出失败");
    }
  }

  function search() {
    const value = identifier.trim().toLowerCase();
    if (!value) {
      message.warning(mode === "id" ? "请输入用户ID" : "请输入账号登录名");
      return;
    }
    if (mode === "id" && !/^\d+$/.test(value)) {
      message.warning("用户ID只能为数字");
      return;
    }
    if (mode === "account" && !/^[a-z0-9][a-z0-9._@-]{3,63}$/.test(value)) {
      message.warning("账号格式不正确：需为注册时使用的账号（登录名）");
      return;
    }
    setResolved(`${mode}:${value}`);
  }

  function submitGrant(values: { points: number; remark?: string }) {
    if (!identifierValue) return;
    grantMutation.mutate({
      identifier: identifierValue,
      points: Number(values.points),
      remark: values.remark ? String(values.remark) : undefined,
    });
  }

  return (
    <Space direction="vertical" size={16} style={{ width: "100%" }}>
      <Card
        title="查询用户"
        extra={
          <Segmented
            value={mode}
            onChange={(value: string | number) => {
              setMode(value as "id" | "account");
              setIdentifier("");
              setResolved(null);
            }}
            options={[
              { label: "按ID", value: "id" },
              { label: "按账号", value: "account" },
            ]}
          />
        }
      >
        <Space.Compact style={{ width: "100%" }}>
          <Input
            value={identifier}
            placeholder={
              mode === "id"
                ? "用户ID（如 20010）"
                : "账号密码登录名（如 alice.demo）"
            }
            allowClear
            onChange={(event) => {
              setIdentifier(event.target.value);
              setResolved(null);
            }}
            onPressEnter={search}
          />
          <Button type="primary" onClick={search}>
            查询用户
          </Button>
        </Space.Compact>
        {accountQuery.isError ? (
          <Alert
            style={{ marginTop: 12 }}
            type="warning"
            showIcon
            message="未找到该ID/账号对应的用户"
            description="用户需先注册/登录一次，才会在 identity 中建档。"
          />
        ) : null}
        {account ? (
          <Descriptions
            style={{ marginTop: 16 }}
            column={3}
            size="small"
            bordered
            labelStyle={{ whiteSpace: "nowrap" }}
            contentStyle={{ whiteSpace: "nowrap" }}
          >
            <Descriptions.Item label="用户ID">{account.userNo ?? "-"}</Descriptions.Item>
            <Descriptions.Item label="UUID">{account.userId}</Descriptions.Item>
            <Descriptions.Item label="昵称">{account.nickname ?? "-"}</Descriptions.Item>
            <Descriptions.Item label="钱包">
              {account.wallet ?? "未绑定（账号密码用户）"}
            </Descriptions.Item>
            <Descriptions.Item label="余额">{formatPoints(account.balance)}</Descriptions.Item>
            <Descriptions.Item label="累计获得">{formatPoints(account.earnedTotal)}</Descriptions.Item>
            <Descriptions.Item label="累计兑换">{formatPoints(account.spentTotal)}</Descriptions.Item>
          </Descriptions>
        ) : null}
      </Card>

      <Card
        title="发放积分"
        extra={
          account ? (
            <Tag color="blue">
              发放给 {pointsAccountLabel(account)}（{mode === "id" ? "ID" : "账号"}）
            </Tag>
          ) : (
            <Tag>请先按{mode === "id" ? "ID" : "账号"}查询用户</Tag>
          )
        }
      >
        <Form form={grantForm} layout="inline" onFinish={submitGrant}>
          <Form.Item name="points" rules={[{ required: true, message: "请输入积分数" }]}>
            <InputNumber min={1} max={1_000_000} placeholder="积分数" style={{ width: 140 }} disabled={!account} />
          </Form.Item>
          <Form.Item name="remark">
            <Input placeholder="备注（选填）" style={{ width: 240 }} disabled={!account} />
          </Form.Item>
          <Form.Item>
            <Button type="primary" htmlType="submit" disabled={!account} loading={grantMutation.isPending}>
              发放
            </Button>
          </Form.Item>
        </Form>
        <Typography.Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0, fontSize: 12 }}>
          支持按用户ID或账号密码登录名发放；发放会写入一条 GRANT 流水，用户端「积分兑换」页余额实时更新。
        </Typography.Paragraph>
      </Card>

      <Card
        title="发放记录"
        extra={
          <Button onClick={() => void exportGrants()}>
            导出 CSV
          </Button>
        }
      >
        <Space wrap size={8} style={{ marginBottom: 12 }}>
          <Input
            value={grantKeyword}
            allowClear
            placeholder="用户ID / 账号 / 昵称"
            style={{ width: 220 }}
            onChange={(event) => setGrantKeyword(event.target.value)}
            onPressEnter={applyGrantFilters}
          />
          <DatePicker.RangePicker
            key={grantRangeKey}
            showTime
            onChange={(dates) =>
              setGrantRange(
                dates && dates[0] && dates[1]
                  ? { from: dates[0].toISOString(), to: dates[1].toISOString() }
                  : null,
              )
            }
          />
          <Button type="primary" onClick={applyGrantFilters}>
            查询
          </Button>
          <Button
            onClick={() => {
              setGrantKeyword("");
              setGrantRange(null);
              setGrantRangeKey((value) => value + 1);
              setGrantPage(1);
              setGrantFilters({});
            }}
          >
            重置
          </Button>
          <Typography.Text type="secondary">共 {grantsQuery.data?.total ?? 0} 条</Typography.Text>
        </Space>
        <Table
          rowKey="id"
          size="small"
          loading={grantsQuery.isLoading}
          dataSource={grantsQuery.data?.items ?? []}
          columns={grantColumns}
          pagination={{
            current: grantPage,
            pageSize: grantSize,
            total: grantsQuery.data?.total ?? 0,
            showSizeChanger: true,
            pageSizeOptions: [10, 20, 50, 100],
            onChange: (nextPage, nextSize) => {
              setGrantPage(nextPage);
              setGrantSize(nextSize);
            },
            showTotal: (total) => `共 ${total} 条`,
          }}
        />
      </Card>

      {account ? (
        <Card title={`积分流水 · ${pointsAccountLabel(account)}`}>
          <Table
            rowKey="id"
            size="small"
            loading={ledgerQuery.isLoading}
            dataSource={ledgerQuery.data ?? []}
            columns={ledgerColumns}
            pagination={{ pageSize: 10, hideOnSinglePage: true }}
          />
        </Card>
      ) : null}
    </Space>
  );
}

function YieldSettingsTab() {
  const queryClient = useQueryClient();
  const [form] = Form.useForm();
  const settingsQuery = useQuery({
    queryKey: ["admin", "points", "yield-settings"],
    queryFn: getPointsYieldSettings,
  });
  const saveMutation = useMutation({
    mutationFn: (values: { monthlyRateBps: number }) =>
      updatePointsYieldSettings(values.monthlyRateBps),
    onSuccess: () => {
      message.success("积分产出月化率已更新，下一期产出按新月化计算");
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "yield-settings"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "保存失败"),
  });

  const ratePercent = (settingsQuery.data?.monthlyRateBps ?? 0) / 100;

  useEffect(() => {
    if (settingsQuery.data) {
      form.setFieldsValue({ ratePercent: settingsQuery.data.monthlyRateBps / 100 });
    }
  }, [settingsQuery.data, form]);

  const examplePeriod = Math.floor((1000 * ratePercent * 10) / (100 * 30));

  return (
    <Card title="积分设置">
      <Typography.Paragraph type="secondary" style={{ fontSize: 12 }}>
        积分产出按消耗的积分本金计算，与 USDT 无关：每 10 天产出一次，最多 180 天（18 期）。
        每期产出 = 积分本金 × 月化率 × 10 / 30；修改月化率后，下一期及之后按新月化计算，已产出的不变。
      </Typography.Paragraph>
      <Form
        form={form}
        layout="inline"
        initialValues={{ ratePercent }}
        onFinish={(values) =>
          saveMutation.mutate({
            monthlyRateBps: Math.round(Number(values.ratePercent) * 100),
          })
        }
      >
        <Form.Item
          name="ratePercent"
          label="月化率（%）"
          rules={[{ required: true, message: "请输入月化率" }]}
        >
          <InputNumber min={0} max={100} step={0.01} precision={2} style={{ width: 160 }} />
        </Form.Item>
        <Form.Item>
          <Button type="primary" htmlType="submit" loading={saveMutation.isPending}>
            保存
          </Button>
        </Form.Item>
      </Form>
      <Space direction="vertical" size={4} style={{ marginTop: 16 }}>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          当前月化率：<Typography.Text strong>{ratePercent.toFixed(2)}%</Typography.Text>
        </Typography.Text>
        <Typography.Text type="secondary" style={{ fontSize: 12 }}>
          示例：本金 1000 积分、月化 {ratePercent.toFixed(2)}% → 每期约 {examplePeriod} 积分，
          18 期合计约 {examplePeriod * 18} 积分。
        </Typography.Text>
      </Space>
    </Card>
  );
}

function RedemptionsTab() {
  const [keyword, setKeyword] = useState("");
  const [teamOfInput, setTeamOfInput] = useState("");
  const [productId, setProductId] = useState<string | undefined>();
  const [status, setStatus] = useState<string | undefined>();
  const [createdFrom, setCreatedFrom] = useState("");
  const [createdTo, setCreatedTo] = useState("");
  const [filters, setFilters] = useState<PointsRedemptionQuery>({});
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(10);
  const [exporting, setExporting] = useState(false);

  const productsQuery = useQuery({
    queryKey: ["admin", "points", "products"],
    queryFn: listPointsProducts,
  });
  const redemptionsQuery = useQuery({
    queryKey: ["admin", "points", "redemptions", filters, page, size],
    queryFn: () => listPointsRedemptions({ ...filters, page, size }),
  });
  const teamSummaryQuery = useQuery({
    queryKey: ["admin", "points", "team-summary", filters.teamOf],
    queryFn: () => getPointsTeamSummary(filters.teamOf as string),
    enabled: Boolean(filters.teamOf),
    retry: false,
  });

  function toIso(value: string): string | undefined {
    if (!value) return undefined;
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? undefined : parsed.toISOString();
  }

  function search() {
    setPage(1);
    setFilters({
      keyword: keyword.trim() || undefined,
      teamOf: teamOfInput.trim() || undefined,
      productId,
      status,
      createdFrom: toIso(createdFrom),
      createdTo: toIso(createdTo),
    });
  }

  function reset() {
    setKeyword("");
    setTeamOfInput("");
    setProductId(undefined);
    setStatus(undefined);
    setCreatedFrom("");
    setCreatedTo("");
    setPage(1);
    setFilters({});
  }

  async function exportCsv() {
    setExporting(true);
    try {
      await exportPointsRedemptions(filters);
    } catch (error) {
      message.error(error instanceof Error ? error.message : "导出失败");
    } finally {
      setExporting(false);
    }
  }

  const columns: ColumnsType<PointsRedemptionAdminView> = [
    {
      title: "订单号",
      dataIndex: "redemptionNo",
      width: 160,
      render: (value: string) => <Typography.Text code copyable style={{ fontSize: 12 }}>{value}</Typography.Text>,
    },
    {
      title: "用户",
      width: 260,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text>{row.nickname ?? "-"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.userNo ? `ID ${row.userNo} · ` : ""}
            {row.wallet ?? (row.loginName ? `账号 ${row.loginName}` : `用户 ${row.userId.slice(0, 8)}`)}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "商品", dataIndex: "productTitle" },
    { title: "消耗积分", dataIndex: "pointsCost", width: 110, render: formatPoints },
    { title: "数量", dataIndex: "quantity", width: 80 },
    {
      title: "状态",
      dataIndex: "status",
      width: 100,
      render: (value: string) =>
        value === "COMPLETED" ? <Tag color="green">兑换成功</Tag> : <Tag>{value}</Tag>,
    },
    {
      title: "兑换时间",
      dataIndex: "createdAt",
      width: 180,
      render: (value: string) => (value ? new Date(value).toLocaleString("zh-CN") : "-"),
    },
  ];

  return (
    <Card
      title="兑换记录"
      extra={
        <Button loading={exporting} onClick={() => void exportCsv()}>
          导出 CSV
        </Button>
      }
    >
      <Space wrap size={8} style={{ marginBottom: 16 }}>
        <Input
          value={keyword}
          allowClear
          placeholder="用户ID / 账号 / 昵称"
          style={{ width: 200 }}
          onChange={(event) => setKeyword(event.target.value)}
          onPressEnter={search}
        />
        <Input
          value={teamOfInput}
          allowClear
          placeholder="按团队：上级用户ID / 账号"
          style={{ width: 200 }}
          onChange={(event) => setTeamOfInput(event.target.value)}
          onPressEnter={search}
        />
        <Select
          allowClear
          value={productId}
          placeholder="全部商品"
          style={{ width: 180 }}
          options={(productsQuery.data ?? []).map((product) => ({
            label: product.title,
            value: product.id,
          }))}
          onChange={(value: string | undefined) => setProductId(value)}
        />
        <Select
          allowClear
          value={status}
          placeholder="全部状态"
          style={{ width: 140 }}
          options={[
            { label: "兑换成功", value: "COMPLETED" },
            { label: "已取消", value: "CANCELLED" },
          ]}
          onChange={(value: string | undefined) => setStatus(value)}
        />
        <Input
          type="datetime-local"
          value={createdFrom}
          style={{ width: 200 }}
          onChange={(event) => setCreatedFrom(event.target.value)}
        />
        <span style={{ color: "#8a8a96" }}>至</span>
        <Input
          type="datetime-local"
          value={createdTo}
          style={{ width: 200 }}
          onChange={(event) => setCreatedTo(event.target.value)}
        />
        <Button type="primary" onClick={search}>
          查询
        </Button>
        <Button onClick={reset}>重置</Button>
      </Space>
      {filters.teamOf ? (
        <Alert
          style={{ marginBottom: 12 }}
          type={teamSummaryQuery.isError ? "warning" : "info"}
          showIcon
          message={
            teamSummaryQuery.isError
              ? "未找到该团队所属用户，已按空结果展示"
              : teamSummaryQuery.data
                ? `团队：${teamSummaryQuery.data.nickname ?? teamSummaryQuery.data.loginName ?? teamSummaryQuery.data.wallet ?? teamSummaryQuery.data.ownerId.slice(0, 8)}（${teamSummaryQuery.data.teamSize} 人）`
                : "团队信息加载中…"
          }
        />
      ) : null}
      <Table
        rowKey="id"
        size="middle"
        loading={redemptionsQuery.isLoading}
        dataSource={redemptionsQuery.data?.items ?? []}
        columns={columns}
        pagination={{
          current: page,
          pageSize: size,
          total: redemptionsQuery.data?.total ?? 0,
          showSizeChanger: true,
          pageSizeOptions: [10, 20, 50, 100],
          onChange: (nextPage, nextSize) => {
            setPage(nextPage);
            setSize(nextSize);
          },
          showTotal: (totalCount) => `共 ${totalCount} 条`,
        }}
      />
    </Card>
  );
}

function YieldsTab() {
  const [keyword, setKeyword] = useState("");
  const [range, setRange] = useState<{ from?: string; to?: string } | null>(null);
  const [filters, setFilters] = useState<PointsYieldQuery>({});
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(10);
  const [exporting, setExporting] = useState(false);

  const query = useQuery({
    queryKey: ["admin", "points", "yields", filters, page, size],
    queryFn: () => listPointsYields({ ...filters, page, size }),
  });

  function applyFilters() {
    setPage(1);
    setFilters({ keyword: keyword.trim() || undefined, createdFrom: range?.from, createdTo: range?.to });
  }

  async function exportCsv() {
    setExporting(true);
    try {
      await exportPointsYields(filters);
    } catch (error) {
      message.error(error instanceof Error ? error.message : "导出失败");
    } finally {
      setExporting(false);
    }
  }

  const columns: ColumnsType<PointsYieldAdminView> = [
    {
      title: "订单号",
      dataIndex: "redemptionNo",
      width: 160,
      render: (value: string | null) => value
        ? <Typography.Text code copyable style={{ fontSize: 12 }}>{value}</Typography.Text>
        : "-",
    },
    {
      title: "用户",
      width: 240,
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.nickname ?? row.loginName ?? "用户"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.userNo ? `ID ${row.userNo} · ` : ""}{row.loginName ?? row.wallet ?? row.userId.slice(0, 8)}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "商品", dataIndex: "productTitle", render: (value: string | null) => value ?? "-" },
    {
      title: "产出积分",
      dataIndex: "points",
      width: 110,
      render: (value: number) => <Typography.Text type="success">+{formatPoints(value)}</Typography.Text>,
    },
    { title: "备注", dataIndex: "remark", render: (value: string | null) => value ?? "-" },
    {
      title: "产出时间",
      dataIndex: "createdAt",
      width: 190,
      render: (value: string) => (value ? new Date(value).toLocaleString("zh-CN") : "-"),
    },
  ];

  return (
    <Card
      title="产出记录"
      extra={
        <Button loading={exporting} onClick={() => void exportCsv()}>
          导出 CSV
        </Button>
      }
    >
      <Space wrap size={8} style={{ marginBottom: 16 }}>
        <Input
          value={keyword}
          allowClear
          placeholder="用户ID / 账号 / 昵称"
          style={{ width: 220 }}
          onChange={(event) => setKeyword(event.target.value)}
          onPressEnter={applyFilters}
        />
        <DatePicker.RangePicker
          showTime
          onChange={(dates) =>
            setRange(dates && dates[0] && dates[1]
              ? { from: dates[0].toISOString(), to: dates[1].toISOString() }
              : null)
          }
        />
        <Button type="primary" onClick={applyFilters}>查询</Button>
        <Button
          onClick={() => {
            setKeyword("");
            setRange(null);
            setFilters({});
            setPage(1);
          }}
        >
          重置
        </Button>
      </Space>
      <Table
        rowKey="id"
        size="middle"
        loading={query.isLoading}
        dataSource={query.data?.items ?? []}
        columns={columns}
        pagination={{
          current: page,
          pageSize: size,
          total: query.data?.total ?? 0,
          showSizeChanger: true,
          onChange: (nextPage, nextSize) => {
            setPage(nextPage);
            setSize(nextSize);
          },
        }}
      />
    </Card>
  );
}

function TeamQueryTab() {
  const [input, setInput] = useState("");
  const [submitted, setSubmitted] = useState("");
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(10);

  const query = useQuery({
    queryKey: ["admin", "points", "team-members", submitted, page, size],
    queryFn: () => listPointsTeamMembers(submitted, page, size),
    enabled: Boolean(submitted),
  });

  const columns: ColumnsType<PointsTeamMember> = [
    { title: "用户ID", dataIndex: "userNo", width: 100, render: (value: number | null) => value ?? "-" },
    {
      title: "用户",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.nickname ?? row.loginName ?? "用户"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.loginName ?? (row.wallet ? `${row.wallet.slice(0, 10)}…` : row.userId.slice(0, 8))}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "钱包地址", dataIndex: "wallet", width: 220, render: (value: string | null) => value ?? "-" },
    {
      title: "角色",
      dataIndex: "roles",
      width: 180,
      render: (roles: string[]) => (roles.length ? roles.map((role) => <Tag key={role}>{role}</Tag>) : "-"),
    },
  ];

  return (
    <Card title="团队查询">
      <Space.Compact style={{ width: 520, marginBottom: 16 }}>
        <Input
          value={input}
          allowClear
          placeholder="输入用户ID或账号"
          onChange={(event) => setInput(event.target.value)}
          onPressEnter={() => {
            setPage(1);
            setSubmitted(input.trim());
          }}
        />
        <Button
          type="primary"
          disabled={!input.trim()}
          onClick={() => {
            setPage(1);
            setSubmitted(input.trim());
          }}
        >
          查询团队
        </Button>
      </Space.Compact>

      {query.isError ? (
        <Alert type="warning" showIcon message="未找到该用户，或其账号不存在" />
      ) : null}
      {query.data ? (
        <>
          <Descriptions size="small" bordered column={4} style={{ marginBottom: 16 }}>
            <Descriptions.Item label="团队所属用户">
              {query.data.owner.nickname ?? query.data.owner.loginName ?? "-"}
            </Descriptions.Item>
            <Descriptions.Item label="用户ID">{query.data.owner.userNo ?? "-"}</Descriptions.Item>
            <Descriptions.Item label="团队人数">{query.data.teamSize}</Descriptions.Item>
            <Descriptions.Item label="账号">{query.data.owner.loginName ?? "-"}</Descriptions.Item>
          </Descriptions>
          <Table
            rowKey="userId"
            size="middle"
            loading={query.isLoading}
            dataSource={query.data.items}
            columns={columns}
            pagination={{
              current: page,
              pageSize: size,
              total: query.data.teamSize,
              showSizeChanger: true,
              onChange: (nextPage, nextSize) => {
                setPage(nextPage);
                setSize(nextSize);
              },
            }}
          />
        </>
      ) : null}
    </Card>
  );
}

export function PointsPage() {
  const productsQuery = useQuery({
    queryKey: ["admin", "points", "products"],
    queryFn: listPointsProducts,
  });
  const totalStock = (productsQuery.data ?? []).reduce((sum, product) => sum + product.stock, 0);
  const totalExchanged = (productsQuery.data ?? []).reduce((sum, product) => sum + product.exchanged, 0);

  return (
    <Space direction="vertical" size={16} style={{ width: "100%" }}>
      <Row gutter={16}>
        <Col span={8}>
          <Card>
            <Statistic title="积分商品" value={productsQuery.data?.length ?? 0} suffix="件" />
          </Card>
        </Col>
        <Col span={8}>
          <Card>
            <Statistic title="库存总量" value={totalStock} suffix="份" />
          </Card>
        </Col>
        <Col span={8}>
          <Card>
            <Statistic title="累计兑换" value={totalExchanged} suffix="份" />
          </Card>
        </Col>
      </Row>
      <Tabs
        items={[
          { key: "products", label: "积分商品", children: <ProductsTab /> },
          { key: "grant", label: "积分发放", children: <GrantTab /> },
          { key: "yield", label: "积分设置", children: <YieldSettingsTab /> },
          { key: "yields", label: "产出记录", children: <YieldsTab /> },
          { key: "team", label: "团队查询", children: <TeamQueryTab /> },
          { key: "redemptions", label: "兑换记录", children: <RedemptionsTab /> },
        ]}
      />
    </Space>
  );
}
