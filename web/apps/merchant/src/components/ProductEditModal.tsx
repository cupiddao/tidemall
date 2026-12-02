import { useEffect, useRef } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Alert,
  Col,
  Divider,
  Form,
  Input,
  InputNumber,
  Modal,
  Row,
  Select,
  Space,
  Spin,
  Typography,
  message,
} from "antd";
import type { FormInstance, FormListFieldData, Rule } from "antd/es/form";
import { formatUsdt } from "@tidemall/shared";
import {
  getProduct,
  listCategories,
  updateProduct,
  type ProductView,
  type UpdateProductPayload,
} from "../lib/api";
import { canEditProductStatus, flattenCategories, productEditBlockedReason } from "../lib/catalog";
import { ImageUploadField } from "./ImageUploadField";

interface SkuFormValue {
  id: string;
  title: string;
  imageUrl: string;
  priceMinor: number | null;
  originalPriceMinor: number | null;
}

interface ProductFormValues {
  title: string;
  subtitle: string;
  description: string;
  coverUrl: string;
  categoryId: string;
  skus: SkuFormValue[];
}

interface FormErrorInfo {
  errorFields: { name: (string | number)[]; errors: string[] }[];
}

const FIELD_LABELS: Record<string, string> = {
  title: "商品标题",
  subtitle: "副标题",
  description: "描述",
  coverUrl: "封面图",
  categoryId: "类目",
};

const SKU_FIELD_LABELS: Record<string, string> = {
  title: "SKU 名称",
  imageUrl: "SKU 图片",
  priceMinor: "售价",
  originalPriceMinor: "原价",
};

function describeField(name: (string | number)[]): string {
  const [head, index, field] = name;
  if (head === "skus" && typeof index === "number") {
    return `SKU ${index + 1} · ${SKU_FIELD_LABELS[String(field)] ?? String(field)}`;
  }
  return FIELD_LABELS[String(head)] ?? String(head);
}

function normalizeText(value: string | null | undefined): string | null {
  const trimmed = (value ?? "").trim();
  return trimmed === "" ? null : trimmed;
}

/**
 * 后端 Spu.update / Sku.update 把 null 当作“不修改”，空字符串也会被 trimToNull 成 null，
 * 因此已有内容无法通过 PUT 清空；这里在本地直接拦截，避免保存成功但页面回显旧值。
 */
function keepExistingRule(label: string, previous: string | null | undefined): Rule {
  return {
    validator: async (_rule, value: unknown) => {
      const prev = (previous ?? "").trim();
      const next = typeof value === "string" ? value.trim() : "";
      if (prev !== "" && next === "") {
        throw new Error(`${label}暂不支持清空：后端会把空值视为“不修改”`);
      }
    },
  };
}

function urlRule(label: string): Rule {
  return {
    validator: async (_rule, value: unknown) => {
      if (typeof value !== "string" || value.trim() === "") return;
      if (!/^(https?:\/\/|\/)\S+$/.test(value.trim())) {
        throw new Error(`${label}需为 http(s):// 或 / 开头的地址`);
      }
    },
  };
}

function toFormValues(product: ProductView): ProductFormValues {
  return {
    title: product.title,
    subtitle: product.subtitle ?? "",
    description: product.description ?? "",
    coverUrl: product.coverUrl ?? "",
    categoryId: product.categoryId,
    skus: product.skus
      .filter((sku) => sku.status === "ACTIVE")
      .map((sku) => ({
        id: sku.id,
        title: sku.title,
        imageUrl: sku.imageUrl ?? "",
        priceMinor: sku.priceMinor,
        originalPriceMinor: sku.originalPriceMinor,
      })),
  };
}

function buildPayload(values: ProductFormValues, product: ProductView): UpdateProductPayload {
  const activeSkus = product.skus.filter((sku) => sku.status === "ACTIVE");
  return {
    categoryId: values.categoryId,
    title: values.title.trim(),
    subtitle: normalizeText(values.subtitle),
    description: normalizeText(values.description),
    coverUrl: normalizeText(values.coverUrl),
    attrs: product.attrs ?? {},
    skus: activeSkus.map((sku, index) => {
      const formSku = values.skus.find((item) => item.id === sku.id) ?? values.skus[index];
      return {
        id: sku.id,
        skuCode: sku.skuCode,
        title: (formSku?.title ?? sku.title).trim(),
        attrs: sku.attrs ?? {},
        imageUrl: normalizeText(formSku?.imageUrl),
        priceMinor: Number(formSku?.priceMinor ?? sku.priceMinor),
        originalPriceMinor:
          formSku?.originalPriceMinor === null || formSku?.originalPriceMinor === undefined
            ? null
            : Number(formSku.originalPriceMinor),
        initialStock: null,
      };
    }),
  };
}

function MinorPriceInput({
  value,
  onChange,
  disabled,
  placeholder,
}: {
  value?: number | null;
  onChange?: (value: number | null) => void;
  disabled?: boolean;
  placeholder?: string;
}) {
  return (
    <Space.Compact style={{ width: "100%" }}>
      <InputNumber
        value={typeof value === "number" ? value : null}
        min={1}
        precision={0}
        style={{ flex: 1 }}
        disabled={disabled}
        placeholder={placeholder}
        onChange={(next) => onChange?.(next === null ? null : Number(next))}
      />
      <Input
        disabled
        style={{ width: 116, textAlign: "right" }}
        value={typeof value === "number" ? formatUsdt(value) : "—"}
      />
    </Space.Compact>
  );
}

function SkuEditor({
  field,
  form,
  sku,
  disabled,
  merchantId,
}: {
  field: FormListFieldData;
  form: FormInstance<ProductFormValues>;
  sku: ProductView["skus"][number];
  disabled: boolean;
  merchantId: string;
}) {
  const index = field.name;
  const originalPriceRule: Rule = {
    validator: async (_rule, value: unknown) => {
      if (value === null || value === undefined || value === "") return;
      const price = form.getFieldValue(["skus", index, "priceMinor"]) as number | null | undefined;
      if (typeof price === "number" && Number(value) < price) {
        throw new Error("原价不能低于售价");
      }
    },
  };

  return (
    <div style={{ border: "1px solid #f0f0f0", borderRadius: 10, padding: 16, marginBottom: 12 }}>
      <Space style={{ marginBottom: 12 }}>
        <Typography.Text strong>SKU {index + 1}</Typography.Text>
        <Typography.Text code>{sku.skuCode}</Typography.Text>
      </Space>
      {/* 保留 SKU id，提交时按 id 对齐后端已有 SKU */}
      <Form.Item name={[field.name, "id"]} hidden>
        <Input />
      </Form.Item>
      <Row gutter={16}>
        <Col span={10}>
          <Form.Item
            name={[field.name, "title"]}
            label="SKU 名称"
            rules={[
              { required: true, whitespace: true, message: "请填写 SKU 名称" },
              { max: 120, message: "SKU 名称最多 120 个字符" },
            ]}
          >
            <Input maxLength={120} disabled={disabled} />
          </Form.Item>
        </Col>
        <Col span={7}>
          <Form.Item
            name={[field.name, "priceMinor"]}
            label="售价（minor）"
            rules={[
              { required: true, message: "请填写售价" },
              { type: "number", min: 1, message: "售价必须为正整数（minor）" },
            ]}
          >
            <MinorPriceInput disabled={disabled} placeholder="129900000 = $129.90" />
          </Form.Item>
        </Col>
        <Col span={7}>
          <Form.Item
            name={[field.name, "originalPriceMinor"]}
            label="原价（minor，可空）"
            dependencies={[["skus", index, "priceMinor"]]}
            rules={[
              originalPriceRule,
              { type: "number", min: 1, message: "原价必须为正整数（minor）" },
            ]}
          >
            <MinorPriceInput disabled={disabled} placeholder="不填表示无划线价" />
          </Form.Item>
        </Col>
        <Col span={24}>
          <Form.Item
            name={[field.name, "imageUrl"]}
            label="SKU 图片"
            rules={[urlRule("SKU 图片"), keepExistingRule("SKU 图片", sku.imageUrl)]}
          >
            <ImageUploadField merchantId={merchantId} disabled={disabled} />
          </Form.Item>
        </Col>
      </Row>
    </div>
  );
}

export interface ProductEditModalProps {
  open: boolean;
  merchantId: string;
  productId: string | null;
  /** 列表行上的状态，详情未加载时用于禁用提示。 */
  fallbackStatus?: string;
  onClose: () => void;
}

/** 商品编辑弹窗：SPU 基础信息 + 已有 SKU 的价格/图片，图片走 POST /media。 */
export function ProductEditModal({
  open,
  merchantId,
  productId,
  fallbackStatus,
  onClose,
}: ProductEditModalProps) {
  const queryClient = useQueryClient();
  const [form] = Form.useForm<ProductFormValues>();
  const initializedFor = useRef<string | null>(null);

  const detailQuery = useQuery({
    queryKey: ["product", merchantId, productId],
    queryFn: () => getProduct(merchantId, productId ?? ""),
    enabled: open && Boolean(productId),
    retry: false,
  });
  const categoriesQuery = useQuery({
    queryKey: ["categories"],
    queryFn: listCategories,
    enabled: open,
  });

  const product = detailQuery.data;
  const status = product?.status ?? fallbackStatus ?? null;
  const editable = canEditProductStatus(status);
  const activeSkus = product?.skus.filter((sku) => sku.status === "ACTIVE") ?? [];
  const disabledSkuCount = (product?.skus.length ?? 0) - activeSkus.length;

  useEffect(() => {
    if (!open) {
      initializedFor.current = null;
      return;
    }
    if (!detailQuery.data) return;
    // 同一商品的窗口聚焦重取数不应覆盖用户正在输入的内容
    if (initializedFor.current === detailQuery.data.id) return;
    initializedFor.current = detailQuery.data.id;
    form.resetFields();
    form.setFieldsValue(toFormValues(detailQuery.data));
  }, [open, detailQuery.data, form]);

  const saveMutation = useMutation({
    mutationFn: (payload: UpdateProductPayload) => {
      if (!productId) return Promise.reject(new Error("缺少商品 ID"));
      return updateProduct(merchantId, productId, payload);
    },
    onSuccess: (updated) => {
      message.success("商品已更新");
      queryClient.setQueryData(["product", merchantId, updated.id], updated);
      void queryClient.invalidateQueries({ queryKey: ["products", merchantId] });
      void queryClient.invalidateQueries({ queryKey: ["product", merchantId, updated.id] });
      onClose();
    },
    // 后端错误（状态不可编辑、MinIO 未启用、校验失败等）原样展示
    onError: (cause) => message.error(cause instanceof Error ? cause.message : "保存失败"),
  });

  function handleFinish(values: ProductFormValues) {
    if (!product) return;
    if (activeSkus.length === 0) {
      message.error("该商品没有可编辑的 SKU，请先恢复或新建 SKU");
      return;
    }
    saveMutation.mutate(buildPayload(values, product));
  }

  function handleFinishFailed(info: FormErrorInfo) {
    const first = info.errorFields[0];
    if (!first) return;
    message.error(`${describeField(first.name)}：${first.errors[0] ?? "校验未通过"}`);
  }

  const categoryOptions = flattenCategories(categoriesQuery.data ?? []).map((category) => ({
    value: category.id,
    label: category.name,
  }));

  return (
    <Modal
      open={open}
      title={product ? `编辑商品 · ${product.title}` : "编辑商品"}
      width={900}
      okText="保存"
      cancelText="取消"
      confirmLoading={saveMutation.isPending}
      okButtonProps={{ disabled: !editable || !product }}
      onOk={() => form.submit()}
      onCancel={onClose}
      destroyOnHidden
    >
      {detailQuery.isLoading ? (
        <div style={{ padding: 24, textAlign: "center" }}>
          <Spin />
        </div>
      ) : null}

      {detailQuery.isError ? (
        <Alert
          type="error"
          showIcon
          message="加载商品失败"
          description={detailQuery.error instanceof Error ? detailQuery.error.message : "未知错误"}
        />
      ) : null}

      {!editable && status ? (
        <Alert
          type="warning"
          showIcon
          style={{ marginBottom: 16 }}
          message={productEditBlockedReason(status)}
          description="仅 DRAFT / REJECTED / OFF_SALE 可编辑；在售商品请先下架，审核中的商品请等待审核结果。"
        />
      ) : null}

      {product?.status === "REJECTED" && product.rejectReason ? (
        <Alert
          type="error"
          showIcon
          style={{ marginBottom: 16 }}
          message="审核驳回原因"
          description={product.rejectReason}
        />
      ) : null}

      {product ? (
        <Form<ProductFormValues>
          form={form}
          layout="vertical"
          disabled={!editable}
          scrollToFirstError={{ behavior: "smooth", block: "center" }}
          onFinish={handleFinish}
          onFinishFailed={handleFinishFailed}
        >
          <Row gutter={16}>
            <Col span={24}>
              <Form.Item
                name="title"
                label="商品标题"
                rules={[
                  { required: true, whitespace: true, message: "请填写商品标题" },
                  { max: 120, message: "商品标题最多 120 个字符" },
                ]}
              >
                <Input maxLength={120} showCount />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item
                name="subtitle"
                label="副标题"
                rules={[
                  { max: 160, message: "副标题最多 160 个字符" },
                  keepExistingRule("副标题", product.subtitle),
                ]}
              >
                <Input maxLength={160} showCount />
              </Form.Item>
            </Col>
            <Col span={12}>
              <Form.Item name="categoryId" label="类目" rules={[{ required: true, message: "请选择类目" }]}>
                <Select
                  showSearch
                  optionFilterProp="label"
                  placeholder="选择类目"
                  options={categoryOptions}
                  loading={categoriesQuery.isLoading}
                />
              </Form.Item>
            </Col>
            <Col span={24}>
              <Form.Item
                name="coverUrl"
                label="封面图"
                rules={[urlRule("封面图"), keepExistingRule("封面图", product.coverUrl)]}
              >
                <ImageUploadField merchantId={merchantId} disabled={!editable} />
              </Form.Item>
            </Col>
            <Col span={24}>
              <Form.Item
                name="description"
                label="描述"
                rules={[
                  { max: 5000, message: "描述最多 5000 个字符" },
                  keepExistingRule("描述", product.description),
                ]}
              >
                <Input.TextArea rows={4} maxLength={5000} showCount />
              </Form.Item>
            </Col>
          </Row>

          <Divider orientation="left" plain>
            SKU（仅可编辑已有 SKU 的价格与图片）
          </Divider>
          {disabledSkuCount > 0 ? (
            <Typography.Text type="secondary" style={{ display: "block", marginBottom: 8 }}>
              另有 {disabledSkuCount} 个已停用 SKU 不在本次编辑范围。
            </Typography.Text>
          ) : null}

          <Form.List name="skus">
            {(fields) => (
              <>
                {fields.map((field) => {
                  const sku = activeSkus[field.name];
                  if (!sku) return null;
                  return (
                    <SkuEditor
                      key={field.key}
                      field={field}
                      form={form}
                      sku={sku}
                      disabled={!editable}
                      merchantId={merchantId}
                    />
                  );
                })}
              </>
            )}
          </Form.List>

          <Typography.Text type="secondary" style={{ fontSize: 12 }}>
            说明：后端 PUT 将空文本视为“不修改”，因此已有副标题/描述/图片地址不支持清空；
            SKU 停用与新增不在本弹窗范围内。
          </Typography.Text>
        </Form>
      ) : null}
    </Modal>
  );
}
