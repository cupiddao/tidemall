import { useState } from "react";
import { QRCodeSVG } from "qrcode.react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Button,
  Card,
  Form,
  Input,
  Modal,
  Popconfirm,
  Select,
  Space,
  Table,
  Tabs,
  Tag,
  Typography,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  changeLoginPassword,
  clearPasswordChangeFlag,
  createAdminAccount,
  forceAdminPasswordChange,
  forceFrontUserPasswordChange,
  confirmMfa,
  disableMfa,
  getMfaStatus,
  setupMfa,
  listAdminAccounts,
  listFrontUsers,
  resetAdminPassword,
  resetFrontUserPassword,
  updateFrontUserStatus,
  type AdminAccountView,
  type FrontUserView,
  type MfaSetup,
} from "../../lib/api";

const ROLE_LABELS: Record<string, string> = {
  PLATFORM_ADMIN: "平台管理员",
  PLATFORM_FINANCE: "财务",
  PLATFORM_SUPPORT: "客服",
  BUYER: "买家",
};

function roleLabel(role: string): string {
  return ROLE_LABELS[role] ?? role;
}

function ChangePasswordForm({
  forced = false,
  onDone,
}: {
  forced?: boolean;
  onDone?: () => void;
}) {
  const [form] = Form.useForm();
  const [pending, setPending] = useState(false);

  async function submit(values: { oldPassword: string; newPassword: string; confirmPassword: string }) {
    if (values.newPassword !== values.confirmPassword) {
      message.error("两次输入的新密码不一致");
      return;
    }
    setPending(true);
    try {
      await changeLoginPassword(values.oldPassword, values.newPassword);
      clearPasswordChangeFlag();
      message.success("登录密码已修改");
      form.resetFields();
      onDone?.();
    } catch (error) {
      message.error(error instanceof Error ? error.message : "修改失败");
    } finally {
      setPending(false);
    }
  }

  return (
    <Form form={form} layout="vertical" onFinish={(values) => void submit(values)} style={{ maxWidth: 420 }}>
      {forced ? (
        <Alert
          style={{ marginBottom: 16 }}
          type="warning"
          showIcon
          message="需要先修改登录密码"
          description="管理员已重置你的密码或要求强制改密，修改后才能继续使用控制台。"
        />
      ) : null}
      <Form.Item name="oldPassword" label="当前密码" rules={[{ required: true, message: "请输入当前密码" }]}>
        <Input.Password placeholder="当前登录密码" autoComplete="current-password" />
      </Form.Item>
      <Form.Item
        name="newPassword"
        label="新密码"
        rules={[
          { required: true, message: "请输入新密码" },
          { min: 8, max: 64, message: "密码长度需在 8-64 位之间" },
        ]}
      >
        <Input.Password placeholder="8-64 位新密码" autoComplete="new-password" />
      </Form.Item>
      <Form.Item
        name="confirmPassword"
        label="确认新密码"
        rules={[{ required: true, message: "请再次输入新密码" }]}
      >
        <Input.Password placeholder="再次输入新密码" autoComplete="new-password" />
      </Form.Item>
      <Button type="primary" htmlType="submit" loading={pending}>
        修改密码
      </Button>
    </Form>
  );
}

export function ForcePasswordChange({ onDone }: { onDone: () => void }) {
  return (
    <div style={{ minHeight: "100vh", display: "grid", placeItems: "center", background: "#f5f5f5" }}>
      <Card title="修改登录密码" style={{ width: 480 }}>
        <ChangePasswordForm forced onDone={onDone} />
      </Card>
    </div>
  );
}

function AdminAccountsTab() {
  const queryClient = useQueryClient();
  const [creating, setCreating] = useState(false);
  const [resetting, setResetting] = useState<AdminAccountView | null>(null);
  const [createForm] = Form.useForm();
  const [resetForm] = Form.useForm();

  const admins = useQuery({ queryKey: ["admin", "system", "admins"], queryFn: listAdminAccounts });

  const createMutation = useMutation({
    mutationFn: createAdminAccount,
    onSuccess: (account) => {
      message.success(`已创建后台账号 ${account.loginName}，首次登录需修改密码`);
      setCreating(false);
      createForm.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "admins"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "创建失败"),
  });
  const resetMutation = useMutation({
    mutationFn: ({ userId, password }: { userId: string; password: string }) =>
      resetAdminPassword(userId, password),
    onSuccess: () => {
      message.success("密码已重置，该账号下次登录需要修改密码");
      setResetting(null);
      resetForm.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "admins"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "重置失败"),
  });
  const forceMutation = useMutation({
    mutationFn: forceAdminPasswordChange,
    onSuccess: () => {
      message.success("已设置强制改密，该账号下次进入控制台前必须修改密码");
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "admins"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "操作失败"),
  });

  const columns: ColumnsType<AdminAccountView> = [
    {
      title: "账号 / 钱包",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.loginName ?? "-"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.wallet ?? "无钱包（账号密码登录）"}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "昵称", dataIndex: "nickname", width: 140, render: (value: string | null) => value ?? "-" },
    {
      title: "角色",
      dataIndex: "roles",
      width: 200,
      render: (roles: string[]) => (
        <Space wrap size={4}>
          {roles.map((role) => (
            <Tag key={role} color="blue">
              {roleLabel(role)}
            </Tag>
          ))}
        </Space>
      ),
    },
    {
      title: "状态",
      dataIndex: "status",
      width: 100,
      render: (value: string) => (value === "ACTIVE" ? <Tag color="green">正常</Tag> : <Tag>{value}</Tag>),
    },
    {
      title: "需改密",
      dataIndex: "mustChangePassword",
      width: 100,
      render: (value: boolean) =>
        value ? <Tag color="orange">待修改</Tag> : <Tag color="default">否</Tag>,
    },
    {
      title: "创建时间",
      dataIndex: "createdAt",
      width: 180,
      render: (value: string) => (value ? new Date(value).toLocaleString("zh-CN") : "-"),
    },
    {
      title: "操作",
      width: 220,
      render: (_, row) => (
        <Space size={8}>
          <Button size="small" onClick={() => setResetting(row)} disabled={!row.loginName}>
            重置密码
          </Button>
          <Popconfirm
            title="强制该账号下次修改密码？"
            description="该账号下次登录后必须修改登录密码才能进入控制台。"
            okText="确认"
            cancelText="取消"
            onConfirm={() => forceMutation.mutate(row.userId)}
          >
            <Button size="small" disabled={!row.loginName} loading={forceMutation.isPending}>
              强制改密
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Card
      title="后台账号"
      extra={
        <Button type="primary" onClick={() => setCreating(true)}>
          新建后台账号
        </Button>
      }
    >
      <Typography.Paragraph type="secondary" style={{ fontSize: 12 }}>
        仅展示拥有平台角色（管理员 / 财务 / 客服）的账号；重置密码后该账号下次登录必须修改密码。
      </Typography.Paragraph>
      <Table
        rowKey="userId"
        size="middle"
        loading={admins.isLoading}
        dataSource={admins.data ?? []}
        columns={columns}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
      />

      <Modal
        title="新建后台账号"
        open={creating}
        onCancel={() => setCreating(false)}
        okText="创建"
        confirmLoading={createMutation.isPending}
        onOk={() => createForm.submit()}
        destroyOnHidden
      >
        <Form
          form={createForm}
          layout="vertical"
          initialValues={{ role: "PLATFORM_ADMIN" }}
          onFinish={(values) =>
            createMutation.mutate({
              username: String(values.username).trim(),
              password: String(values.password),
              role: String(values.role),
            })
          }
        >
          <Form.Item
            name="username"
            label="登录账号"
            rules={[{ required: true, message: "请输入登录账号" }, { min: 5, max: 64 }]}
          >
            <Input placeholder="如 ops.lead（5-64 位）" autoComplete="off" />
          </Form.Item>
          <Form.Item
            name="password"
            label="初始密码"
            rules={[{ required: true, message: "请输入初始密码" }, { min: 8, max: 64 }]}
            extra="创建后该账号首次登录会被要求修改密码"
          >
            <Input.Password placeholder="8-64 位初始密码" autoComplete="new-password" />
          </Form.Item>
          <Form.Item name="role" label="角色" rules={[{ required: true }]}>
            <Select
              options={[
                { value: "PLATFORM_ADMIN", label: "平台管理员" },
                { value: "PLATFORM_FINANCE", label: "财务" },
                { value: "PLATFORM_SUPPORT", label: "客服" },
              ]}
            />
          </Form.Item>
        </Form>
      </Modal>

      <Modal
        title={resetting ? `重置密码 · ${resetting.loginName ?? ""}` : "重置密码"}
        open={Boolean(resetting)}
        onCancel={() => setResetting(null)}
        okText="重置"
        confirmLoading={resetMutation.isPending}
        onOk={() => resetForm.submit()}
        destroyOnHidden
      >
        <Form
          form={resetForm}
          layout="vertical"
          onFinish={(values) =>
            resetMutation.mutate({ userId: resetting!.userId, password: String(values.password) })
          }
        >
          <Form.Item
            name="password"
            label="新密码"
            rules={[{ required: true, message: "请输入新密码" }, { min: 8, max: 64 }]}
            extra="重置后该账号下次登录必须修改密码"
          >
            <Input.Password placeholder="8-64 位新密码" autoComplete="new-password" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  );
}

function FrontUsersTab() {
  const queryClient = useQueryClient();
  const [keyword, setKeyword] = useState("");
  const [status, setStatus] = useState<string | undefined>();
  const [page, setPage] = useState(1);
  const [size, setSize] = useState(10);
  const [filters, setFilters] = useState<{ keyword?: string; status?: string }>({});
  const [resetting, setResetting] = useState<FrontUserView | null>(null);
  const [resetForm] = Form.useForm();

  const users = useQuery({
    queryKey: ["admin", "system", "front-users", filters, page, size],
    queryFn: () => listFrontUsers({ ...filters, page, size }),
  });
  const statusMutation = useMutation({
    mutationFn: ({ userId, next }: { userId: string; next: string }) =>
      updateFrontUserStatus(userId, next),
    onSuccess: (user) => {
      message.success(`${user.nickname ?? user.loginName ?? "用户"} 已${user.status === "FROZEN" ? "冻结" : "启用"}`);
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "front-users"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "操作失败"),
  });
  const resetMutation = useMutation({
    mutationFn: ({ userId, password }: { userId: string; password: string }) =>
      resetFrontUserPassword(userId, password),
    onSuccess: () => {
      message.success("密码已重置，该账号下次登录需要修改密码");
      setResetting(null);
      resetForm.resetFields();
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "front-users"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "重置失败"),
  });
  const forceMutation = useMutation({
    mutationFn: forceFrontUserPasswordChange,
    onSuccess: () => {
      message.success("已设置强制改密，该账号下次登录必须修改密码");
      void queryClient.invalidateQueries({ queryKey: ["admin", "system", "front-users"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "操作失败"),
  });

  const columns: ColumnsType<FrontUserView> = [
    { title: "用户ID", dataIndex: "userNo", width: 100, render: (value: number | null) => value ?? "-" },
    {
      title: "账号 / 钱包",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.loginName ?? "-"}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            {row.wallet ?? "无钱包（账号密码登录）"}
          </Typography.Text>
        </Space>
      ),
    },
    { title: "昵称", dataIndex: "nickname", width: 120, render: (value: string | null) => value ?? "-" },
    {
      title: "角色",
      dataIndex: "roles",
      width: 180,
      render: (roles: string[]) => (
        <Space wrap size={4}>
          {roles.map((role) => (
            <Tag key={role} color={role === "MERCHANT_OWNER" ? "gold" : "blue"}>
              {ROLE_LABELS[role] ?? role}
            </Tag>
          ))}
        </Space>
      ),
    },
    {
      title: "状态",
      dataIndex: "status",
      width: 100,
      render: (value: string) =>
        value === "ACTIVE" ? <Tag color="green">正常</Tag> : <Tag color="red">已冻结</Tag>,
    },
    {
      title: "需改密",
      dataIndex: "mustChangePassword",
      width: 90,
      render: (value: boolean) => (value ? <Tag color="orange">待修改</Tag> : <Tag>否</Tag>),
    },
    { title: "邀请码", dataIndex: "inviteCode", width: 140 },
    {
      title: "创建时间",
      dataIndex: "createdAt",
      width: 170,
      render: (value: string) => (value ? new Date(value).toLocaleString("zh-CN") : "-"),
    },
    {
      title: "操作",
      width: 260,
      render: (_, row) => (
        <Space size={8}>
          <Popconfirm
            title={row.status === "ACTIVE" ? "冻结该账号？" : "启用该账号？"}
            description={row.status === "ACTIVE" ? "冻结后该账号将无法登录移动端。" : "启用后该账号可正常登录。"}
            okText="确认"
            cancelText="取消"
            onConfirm={() =>
              statusMutation.mutate({ userId: row.userId, next: row.status === "ACTIVE" ? "FROZEN" : "ACTIVE" })
            }
          >
            <Button size="small" danger={row.status === "ACTIVE"} loading={statusMutation.isPending}>
              {row.status === "ACTIVE" ? "冻结" : "启用"}
            </Button>
          </Popconfirm>
          <Button size="small" disabled={!row.loginName} onClick={() => setResetting(row)}>
            重置密码
          </Button>
          <Popconfirm
            title="强制该账号下次修改密码？"
            okText="确认"
            cancelText="取消"
            onConfirm={() => forceMutation.mutate(row.userId)}
          >
            <Button size="small" disabled={!row.loginName} loading={forceMutation.isPending}>
              强制改密
            </Button>
          </Popconfirm>
        </Space>
      ),
    },
  ];

  return (
    <Card title="前端账号">
      <Space wrap size={8} style={{ marginBottom: 16 }}>
        <Input
          value={keyword}
          allowClear
          placeholder="钱包地址 / 账号 / 昵称"
          style={{ width: 220 }}
          onChange={(event) => setKeyword(event.target.value)}
          onPressEnter={() => {
            setPage(1);
            setFilters({ keyword: keyword.trim() || undefined, status });
          }}
        />
        <Select
          allowClear
          value={status}
          placeholder="全部状态"
          style={{ width: 140 }}
          options={[
            { value: "ACTIVE", label: "正常" },
            { value: "FROZEN", label: "已冻结" },
          ]}
          onChange={(value: string | undefined) => setStatus(value)}
        />
        <Button
          type="primary"
          onClick={() => {
            setPage(1);
            setFilters({ keyword: keyword.trim() || undefined, status });
          }}
        >
          查询
        </Button>
        <Button
          onClick={() => {
            setKeyword("");
            setStatus(undefined);
            setPage(1);
            setFilters({});
          }}
        >
          重置
        </Button>
        <Typography.Text type="secondary">共 {users.data?.total ?? 0} 条</Typography.Text>
      </Space>

      <Table
        rowKey="userId"
        size="middle"
        loading={users.isLoading}
        dataSource={users.data?.items ?? []}
        columns={columns}
        pagination={{
          current: page,
          pageSize: size,
          total: users.data?.total ?? 0,
          showSizeChanger: true,
          pageSizeOptions: [10, 20, 50, 100],
          onChange: (nextPage, nextSize) => {
            setPage(nextPage);
            setSize(nextSize);
          },
          showTotal: (total) => `共 ${total} 条`,
        }}
      />

      <Modal
        title={resetting ? `重置密码 · ${resetting.loginName ?? ""}` : "重置密码"}
        open={Boolean(resetting)}
        onCancel={() => setResetting(null)}
        okText="重置"
        confirmLoading={resetMutation.isPending}
        onOk={() => resetForm.submit()}
        destroyOnHidden
      >
        <Form
          form={resetForm}
          layout="vertical"
          onFinish={(values) =>
            resetMutation.mutate({ userId: resetting!.userId, password: String(values.password) })
          }
        >
          <Form.Item
            name="password"
            label="新密码"
            rules={[{ required: true, message: "请输入新密码" }, { min: 8, max: 64 }]}
            extra="重置后该账号下次登录必须修改密码"
          >
            <Input.Password placeholder="8-64 位新密码" autoComplete="new-password" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  );
}

function MfaTab() {
  const queryClient = useQueryClient();
  const status = useQuery({ queryKey: ["admin", "mfa", "status"], queryFn: getMfaStatus });
  const [setup, setSetup] = useState<MfaSetup | null>(null);
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);

  const setupMutation = useMutation({
    mutationFn: setupMfa,
    onSuccess: (data) => { setSetup(data); setError(null); },
    onError: (cause) => setError(cause instanceof Error ? cause.message : "开启失败"),
  });
  const confirmMutation = useMutation({
    mutationFn: () => confirmMfa(code.trim()),
    onSuccess: () => {
      message.success("两步验证已开启");
      setSetup(null);
      setCode("");
      void queryClient.invalidateQueries({ queryKey: ["admin", "mfa", "status"] });
    },
    onError: (cause) => {
      const text = cause instanceof Error ? cause.message : "验证码错误";
      // 设置已过期/被清理时，直接回到「开启两步验证」，提示重新生成二维码
      if (text.includes("请先开始 MFA 设置")) {
        setSetup(null);
        setCode("");
        setError("MFA 设置已过期，请重新点击「开启两步验证」生成新二维码");
        return;
      }
      setError(text);
    },
  });
  const disableMutation = useMutation({
    mutationFn: () => disableMfa(code.trim()),
    onSuccess: () => {
      message.success("两步验证已关闭");
      setCode("");
      void queryClient.invalidateQueries({ queryKey: ["admin", "mfa", "status"] });
    },
    onError: (cause) => setError(cause instanceof Error ? cause.message : "关闭失败"),
  });

  if (status.isLoading) return <Card title="两步验证" loading />;

  if (status.data?.enabled) {
    return (
      <Card title="两步验证">
        <Alert type="success" showIcon message="两步验证已开启"
          description="登录时需要输入身份验证器中的 6 位动态验证码。建议将恢复码保存在离线安全位置。" />
        <Typography.Paragraph type="secondary" style={{ marginTop: 16 }}>
          如需关闭，请输入当前动态验证码或恢复码。
        </Typography.Paragraph>
        <Space.Compact style={{ width: 360 }}>
          <Input value={code} onChange={(event) => setCode(event.target.value)} placeholder="动态码 / 恢复码" />
          <Button danger loading={disableMutation.isPending} onClick={() => disableMutation.mutate()}>关闭 MFA</Button>
        </Space.Compact>
        {error ? <Alert style={{ marginTop: 12 }} type="error" message={error} showIcon /> : null}
      </Card>
    );
  }

  return (
    <Card title="两步验证">
      {!setup ? (
        <>
          <Typography.Paragraph type="secondary">
            开启后，登录平台后台需要额外输入身份验证器（Google Authenticator / 1Password 等）的 6 位动态码。
          </Typography.Paragraph>
          <Button type="primary" loading={setupMutation.isPending} onClick={() => setupMutation.mutate()}>
            开启两步验证
          </Button>
          {error ? <Alert style={{ marginTop: 12 }} type="error" message={error} showIcon /> : null}
        </>
      ) : (
        <>
          <Alert type="warning" showIcon message="请立即完成绑定"
            description="使用身份验证器扫描二维码（或手动输入密钥），输入生成的 6 位验证码完成开启。恢复码只显示这一次。" />
          <div style={{ display: "flex", gap: 24, alignItems: "flex-start", flexWrap: "wrap", marginTop: 16 }}>
            <div style={{
              padding: 12,
              background: "#fff",
              border: "1px solid #f0f0f0",
              borderRadius: 8,
              lineHeight: 0,
            }}>
              <QRCodeSVG value={setup.otpauthUrl} size={180} level="M" includeMargin />
            </div>
            <div style={{ flex: 1, minWidth: 280 }}>
              <Typography.Paragraph type="secondary" style={{ marginBottom: 8 }}>
                扫码添加后，身份验证器会每 30 秒生成 6 位动态码。
              </Typography.Paragraph>
              <Typography.Paragraph style={{ marginBottom: 8 }}>
                密钥：<Typography.Text copyable code>{setup.secret}</Typography.Text>
              </Typography.Paragraph>
              <Typography.Paragraph type="secondary" style={{ wordBreak: "break-all", marginBottom: 8 }}>
                otpauth：<Typography.Text copyable>{setup.otpauthUrl}</Typography.Text>
              </Typography.Paragraph>
              <Typography.Paragraph style={{ marginBottom: 0 }}>
                恢复码（每个仅可使用一次）：
                <Typography.Text copyable code>{setup.recoveryCodes.join("  ")}</Typography.Text>
              </Typography.Paragraph>
            </div>
          </div>
          <Space.Compact style={{ width: 360 }}>
            <Input value={code} onChange={(event) => setCode(event.target.value)} placeholder="输入 6 位动态验证码" />
            <Button type="primary" loading={confirmMutation.isPending} onClick={() => confirmMutation.mutate()}>
              完成绑定
            </Button>
          </Space.Compact>
          {error ? <Alert style={{ marginTop: 12 }} type="error" message={error} showIcon /> : null}
        </>
      )}
    </Card>
  );
}

export function SystemPage() {
  return (
    <Tabs
      items={[
        { key: "admins", label: "后台账号", children: <AdminAccountsTab /> },
        { key: "front-users", label: "前端账号", children: <FrontUsersTab /> },
        { key: "mfa", label: "两步验证", children: <MfaTab /> },
        {
          key: "password",
          label: "修改登录密码",
          children: (
            <Card title="修改登录密码">
              <ChangePasswordForm />
            </Card>
          ),
        },
      ]}
    />
  );
}
