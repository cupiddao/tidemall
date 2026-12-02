import { useState } from "react";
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
  Modal,
  Row,
  Space,
  Statistic,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  changePointsProductStatus,
  createPointsProduct,
  findPointsAccount,
  grantPoints,
  listPointsLedger,
  listPointsProducts,
  listPointsRedemptions,
  type PointsLedgerView,
  type PointsProductView,
  type PointsRedemptionView,
} from "../../lib/api";

function formatPoints(value: number): string {
  return value.toLocaleString("zh-CN");
}

function statusTag(status: string) {
  return status === "ACTIVE" ? <Tag color="green">上架中</Tag> : <Tag>已下架</Tag>;
}

function CreateProductModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const queryClient = useQueryClient();
  const [form] = Form.useForm();
  const mutation = useMutation({
    mutationFn: createPointsProduct,
    onSuccess: (product) => {
      message.success(`积分商品「${product.title}」已发布`);
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "products"] });
      form.resetFields();
      onClose();
    },
    onError: (error) => {
      message.error(error instanceof Error ? error.message : "发布失败");
    },
  });

  return (
    <Modal
      title="发布积分商品"
      open={open}
      onCancel={onClose}
      okText="发布"
      confirmLoading={mutation.isPending}
      onOk={() => form.submit()}
      destroyOnHidden
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{ coverUrl: "/icons/icon.svg", perUserLimit: 1, sort: 0, stock: 100 }}
        onFinish={(values) => mutation.mutate(values)}
      >
        <Form.Item name="title" label="商品名称" rules={[{ required: true, max: 120 }]}>
          <Input placeholder="例如：Sonic 降噪耳机 兑换券" />
        </Form.Item>
        <Form.Item name="subtitle" label="副标题" rules={[{ max: 200 }]}>
          <Input placeholder="选填，例如：限量 100 份" />
        </Form.Item>
        <Form.Item name="coverUrl" label="封面图地址" rules={[{ required: true, max: 512 }]}>
          <Input placeholder="/icons/icon.svg 或 https://..." />
        </Form.Item>
        <Row gutter={12}>
          <Col span={8}>
            <Form.Item name="pointsPrice" label="所需积分" rules={[{ required: true, type: "number", min: 1 }]}>
              <InputNumber min={1} style={{ width: "100%" }} />
            </Form.Item>
          </Col>
          <Col span={8}>
            <Form.Item name="stock" label="库存" rules={[{ required: true, type: "number", min: 0 }]}>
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
  const [creating, setCreating] = useState(false);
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

  const columns: ColumnsType<PointsProductView> = [
    {
      title: "商品",
      dataIndex: "title",
      render: (_: string, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.title}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.subtitle ?? "-"}
          </Typography.Text>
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
      width: 140,
      render: (_, row) => (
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
      ),
    },
  ];

  return (
    <Card
      title="积分商品"
      extra={
        <Button type="primary" onClick={() => setCreating(true)}>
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
      <CreateProductModal open={creating} onClose={() => setCreating(false)} />
    </Card>
  );
}

function GrantTab() {
  const queryClient = useQueryClient();
  const [wallet, setWallet] = useState("");
  const [activeWallet, setActiveWallet] = useState<string | null>(null);
  const [form] = Form.useForm();

  const accountQuery = useQuery({
    queryKey: ["admin", "points", "account", activeWallet],
    queryFn: () => findPointsAccount(activeWallet as string),
    enabled: Boolean(activeWallet),
    retry: false,
  });
  const ledgerQuery = useQuery({
    queryKey: ["admin", "points", "ledger", accountQuery.data?.userId],
    queryFn: () => listPointsLedger(accountQuery.data!.userId),
    enabled: Boolean(accountQuery.data?.userId),
  });
  const grantMutation = useMutation({
    mutationFn: grantPoints,
    onSuccess: (account) => {
      message.success(`已发放积分，${account.wallet} 当前余额 ${formatPoints(account.balance)}`);
      form.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "account"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "points", "ledger"] });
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

  return (
    <Space direction="vertical" size={16} style={{ width: "100%" }}>
      <Card title="按钱包或账号查询积分账户">
        <Space.Compact style={{ width: "100%" }}>
          <Input
            value={wallet}
            placeholder="0x... 钱包地址，或账号密码登录名"
            allowClear
            onChange={(event) => setWallet(event.target.value)}
            onPressEnter={() => setActiveWallet(wallet.trim().toLowerCase())}
          />
          <Button type="primary" onClick={() => setActiveWallet(wallet.trim().toLowerCase())}>
            查询
          </Button>
        </Space.Compact>
        {accountQuery.isError ? (
          <Alert
            style={{ marginTop: 12 }}
            type="warning"
            showIcon
            message="未找到该钱包对应的用户"
            description="用户需先通过钱包或账号注册/登录一次，才会在 identity 中建档。"
          />
        ) : null}
        {accountQuery.data ? (
          <Descriptions
            style={{ marginTop: 16 }}
            column={3}
            size="small"
            bordered
            labelStyle={{ whiteSpace: "nowrap" }}
            contentStyle={{ whiteSpace: "nowrap" }}
          >
            <Descriptions.Item label="用户 ID">{accountQuery.data.userId}</Descriptions.Item>
            <Descriptions.Item label="钱包">{accountQuery.data.wallet}</Descriptions.Item>
            <Descriptions.Item label="余额">{formatPoints(accountQuery.data.balance)}</Descriptions.Item>
            <Descriptions.Item label="累计获得">{formatPoints(accountQuery.data.earnedTotal)}</Descriptions.Item>
            <Descriptions.Item label="累计兑换">{formatPoints(accountQuery.data.spentTotal)}</Descriptions.Item>
          </Descriptions>
        ) : null}
      </Card>

      <Card title="发放积分">
        <Form
          form={form}
          layout="inline"
          initialValues={{ wallet }}
          onFinish={(values) =>
            grantMutation.mutate({
              wallet: String(values.wallet).trim().toLowerCase(),
              points: Number(values.points),
              remark: values.remark ? String(values.remark) : undefined,
            })
          }
        >
          <Form.Item name="wallet" rules={[{ required: true, message: "请输入钱包地址" }]}>
            <Input placeholder="用户钱包 0x..." style={{ width: 380 }} />
          </Form.Item>
          <Form.Item name="points" rules={[{ required: true, message: "请输入积分数" }]}>
            <InputNumber min={1} max={1_000_000} placeholder="积分" style={{ width: 140 }} />
          </Form.Item>
          <Form.Item name="remark">
            <Input placeholder="备注（选填）" style={{ width: 220 }} />
          </Form.Item>
          <Form.Item>
            <Button type="primary" htmlType="submit" loading={grantMutation.isPending}>
              发放
            </Button>
          </Form.Item>
        </Form>
        <Typography.Paragraph type="secondary" style={{ marginTop: 12, marginBottom: 0, fontSize: 12 }}>
          发放会写入一条 GRANT 流水，用户端「积分兑换」页余额实时更新。
        </Typography.Paragraph>
      </Card>

      {accountQuery.data ? (
        <Card title={`积分流水 · ${accountQuery.data.wallet}`}>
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

function RedemptionsTab() {
  const redemptionsQuery = useQuery({
    queryKey: ["admin", "points", "redemptions"],
    queryFn: () => listPointsRedemptions(),
  });

  const columns: ColumnsType<PointsRedemptionView> = [
    { title: "商品", dataIndex: "productTitle" },
    { title: "消耗积分", dataIndex: "pointsCost", width: 120, render: formatPoints },
    { title: "数量", dataIndex: "quantity", width: 80 },
    { title: "状态", dataIndex: "status", width: 110 },
    {
      title: "兑换时间",
      dataIndex: "createdAt",
      width: 200,
      render: (value: string) => new Date(value).toLocaleString("zh-CN"),
    },
  ];

  return (
    <Card title="兑换记录">
      <Table
        rowKey="id"
        size="middle"
        loading={redemptionsQuery.isLoading}
        dataSource={redemptionsQuery.data ?? []}
        columns={columns}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
      />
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
          { key: "redemptions", label: "兑换记录", children: <RedemptionsTab /> },
        ]}
      />
    </Space>
  );
}
