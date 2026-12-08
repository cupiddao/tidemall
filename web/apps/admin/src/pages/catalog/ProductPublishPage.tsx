import { useEffect, useMemo, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Button,
  Card,
  Form,
  Input,
  InputNumber,
  Modal,
  Select,
  Space,
  Table,
  Tag,
  Typography,
  Upload,
  message,
} from "antd";
import type { ColumnsType } from "antd/es/table";
import {
  createPlatformProduct,
  getPlatformProduct,
  getPointsYieldSettings,
  listCategories,
  listReviewProducts,
  type CategoryNode,
  updatePlatformProduct,
  uploadProductCover,
  type ProductSummary,
} from "../../lib/api";

const STATUS_LABELS: Record<string, string> = {
  DRAFT: "草稿",
  PENDING: "待审核",
  ON_SALE: "在售",
  OFF_SALE: "已下架",
  REJECTED: "已驳回",
};

function categoryOptions(nodes: CategoryNode[], prefix = ""): { value: string; label: string }[] {
  return nodes.flatMap((node) => {
    const label = prefix ? `${prefix} / ${node.name}` : node.name;
    return [
      ...(node.children.length ? [] : [{ value: node.id, label }]),
      ...categoryOptions(node.children, label),
    ];
  });
}

export function ProductPublishPage() {
  const queryClient = useQueryClient();
  const [open, setOpen] = useState(false);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [form] = Form.useForm();
  const [coverPreview, setCoverPreview] = useState<string | null>(null);
  const [uploadingCover, setUploadingCover] = useState(false);
  const editingDetail = useQuery({
    queryKey: ["admin", "product", editingId],
    queryFn: () => getPlatformProduct(editingId!),
    enabled: open && Boolean(editingId),
  });

  const products = useQuery({ queryKey: ["admin", "products", "publish"], queryFn: () => listReviewProducts({ size: 100, status: "ALL" }) });
  const categories = useQuery({ queryKey: ["admin", "categories"], queryFn: listCategories });
  const settings = useQuery({ queryKey: ["admin", "points", "yield-settings"], queryFn: getPointsYieldSettings });
  const pointsPerUsdt = settings.data?.pointsPerUsdt ?? 100;
  const choices = useMemo(() => categoryOptions(categories.data ?? []), [categories.data]);
  useEffect(() => {
    const detail = editingDetail.data;
    if (!open || !detail) return;
    const sku = detail.skus[0];
    form.setFieldsValue({
      title: detail.title,
      subtitle: detail.subtitle ?? undefined,
      description: detail.description ?? undefined,
      categoryId: detail.categoryId,
      coverUrl: detail.coverUrl ?? undefined,
      points: sku ? Math.max(1, Math.ceil((sku.priceMinor * pointsPerUsdt) / 1_000_000)) : 1,
      stock: sku?.available ?? 0,
      skuTitle: sku?.title ?? "默认规格",
    });
    setCoverPreview(detail.coverUrl ?? null);
  }, [editingDetail.data, open, pointsPerUsdt, form]);

  const publishMutation = useMutation({
    mutationFn: (values: {
      title: string;
      subtitle?: string;
      description?: string;
      coverUrl?: string;
      categoryId: string;
      points: number;
      stock: number;
      skuTitle?: string;
    }) => {
      const priceMinor = Math.max(1, Math.round((values.points * 1_000_000) / pointsPerUsdt));
      const payload = {
        categoryId: values.categoryId,
        title: values.title,
        subtitle: values.subtitle,
        description: values.description,
        coverUrl: values.coverUrl,
        priceMinor,
        stock: values.stock,
        skuTitle: values.skuTitle,
      };
      return editingId ? updatePlatformProduct(editingId, payload) : createPlatformProduct(payload);
    },
    onSuccess: (product) => {
      message.success(editingId ? `「${product.title}」已更新` : `「${product.title}」已发布上架`);
      closeModal();
      void queryClient.invalidateQueries({ queryKey: ["admin", "products"] });
      void queryClient.invalidateQueries({ queryKey: ["admin", "product"] });
    },
    onError: (error) => message.error(error instanceof Error ? error.message : "保存失败"),
  });

  async function handleCover(file: File) {
    if (!["image/png", "image/jpeg", "image/webp", "image/gif"].includes(file.type)) {
      message.error("仅支持 PNG / JPEG / WebP / GIF 图片");
      return;
    }
    if (file.size > 2 * 1024 * 1024) {
      message.error("封面图片不能超过 2MB");
      return;
    }
    setUploadingCover(true);
    try {
      const stored = await uploadProductCover(file);
      form.setFieldsValue({ coverUrl: stored.url });
      setCoverPreview(stored.url);
      message.success("封面上传成功");
    } catch (error) {
      message.error(error instanceof Error ? error.message : "封面上传失败");
    } finally {
      setUploadingCover(false);
    }
  }

  function closeModal() {
    setOpen(false);
    setEditingId(null);
    setCoverPreview(null);
    form.resetFields();
  }

  function openCreate() {
    setEditingId(null);
    setCoverPreview(null);
    form.resetFields();
    setOpen(true);
  }

  function openEdit(id: string) {
    setEditingId(id);
    setCoverPreview(null);
    form.resetFields();
    setOpen(true);
  }

  const columns: ColumnsType<ProductSummary> = [
    {
      title: "商品",
      render: (_, row) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{row.title}</Typography.Text>
          <Typography.Text type="secondary" style={{ fontSize: 12 }}>{row.subtitle ?? "-"}</Typography.Text>
        </Space>
      ),
    },
    {
      title: "类目",
      dataIndex: "categoryId",
      width: 160,
      render: (value: string) => choices.find((item) => item.value === value)?.label ?? "-",
    },
    {
      title: "积分价",
      width: 120,
      render: (_, row) => {
        const points = Math.max(1, Math.ceil((row.minPriceMinor * pointsPerUsdt) / 1_000_000));
        return <Typography.Text strong>{points.toLocaleString("zh-CN")} 积分</Typography.Text>;
      },
    },
    {
      title: "状态",
      dataIndex: "status",
      width: 100,
      render: (value: string) => (
        <Tag color={value === "ON_SALE" ? "green" : value === "REJECTED" ? "red" : "default"}>
          {STATUS_LABELS[value] ?? value}
        </Tag>
      ),
    },
    {
      title: "创建时间",
      dataIndex: "createdAt",
      width: 180,
      render: (value: string) => (value ? new Date(value).toLocaleString("zh-CN") : "-"),
    },
    {
      title: "操作",
      width: 100,
      render: (_, row) => (
        <Button size="small" onClick={() => openEdit(row.id)}>编辑</Button>
      ),
    },
  ];

  return (
    <Card
      title="商品发布"
      extra={<Button type="primary" onClick={openCreate}>发布商品</Button>}
    >
      <Typography.Paragraph type="secondary" style={{ fontSize: 12 }}>
        平台自营商品，发布后立即上架；积分价直接填写（不再展示 USDT 价格）。
      </Typography.Paragraph>
      <Table
        rowKey="id"
        size="middle"
        loading={products.isLoading}
        dataSource={products.data?.items ?? []}
        columns={columns}
        pagination={{ pageSize: 10, hideOnSinglePage: true }}
      />

      <Modal
        title={editingId ? "编辑商品" : "发布商品"}
        open={open}
        onCancel={closeModal}
        okText={editingId ? "保存修改" : "发布并上架"}
        confirmLoading={publishMutation.isPending}
        onOk={() => form.submit()}
        destroyOnHidden
        width={640}
      >
        <Form form={form} layout="vertical" onFinish={(values) => publishMutation.mutate(values)}>
          <Form.Item name="title" label="商品名称" rules={[{ required: true, max: 120 }]}>
            <Input placeholder="例如：Sonic 降噪耳机" />
          </Form.Item>
          <Form.Item name="subtitle" label="副标题" rules={[{ max: 160 }]}>
            <Input placeholder="选填" />
          </Form.Item>
          <Form.Item name="categoryId" label="类目" rules={[{ required: true, message: "请选择类目" }]}>
            <Select showSearch optionFilterProp="label" options={choices} placeholder="选择末级类目" />
          </Form.Item>
          <Space size={12} style={{ display: "flex" }} align="start">
            <Form.Item name="points" label="积分价" rules={[{ required: true, type: "number", min: 1 }]} style={{ flex: 1 }}>
              <InputNumber min={1} style={{ width: "100%" }} placeholder="兑换所需积分" />
            </Form.Item>
            <Form.Item name="stock" label="库存" rules={[{ required: true, type: "number", min: 0 }]} style={{ flex: 1 }}>
              <InputNumber min={0} style={{ width: "100%" }} />
            </Form.Item>
            <Form.Item name="skuTitle" label="规格名称" style={{ flex: 1 }}>
              <Input placeholder="默认规格" />
            </Form.Item>
          </Space>
          <Form.Item label="封面图片">
            <Space direction="vertical" size={8}>
              {coverPreview ? (
                <img src={coverPreview} alt="封面预览"
                  style={{ height: 96, width: 128, objectFit: "cover", borderRadius: 8, border: "1px solid #f0f0f0" }} />
              ) : null}
              <Upload
                accept="image/png,image/jpeg,image/webp,image/gif"
                showUploadList={false}
                beforeUpload={(file) => { void handleCover(file); return false; }}
              >
                <Button loading={uploadingCover}>{coverPreview ? "重新上传封面" : "上传封面（≤2MB）"}</Button>
              </Upload>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                图片上传到对象存储；也可手动填写外链。
              </Typography.Text>
            </Space>
          </Form.Item>
          <Form.Item name="coverUrl" label="封面 URL（自动填入，可修改）" rules={[{ max: 512 }]}>
            <Input placeholder="/icons/icon.svg 或 https://..." />
          </Form.Item>
          <Form.Item name="description" label="商品描述" rules={[{ max: 5000 }]}>
            <Input.TextArea rows={3} placeholder="选填" />
          </Form.Item>
        </Form>
      </Modal>
    </Card>
  );
}
