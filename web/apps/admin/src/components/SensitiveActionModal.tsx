import type { ReactNode } from "react";
import { useEffect } from "react";
import { Alert, Form, Input, Modal, Typography } from "antd";

export interface SensitiveActionModalProps {
  open: boolean;
  title: string;
  description?: ReactNode;
  /** 提示该理由会进入审计日志。 */
  auditHint?: string;
  confirmText?: string;
  danger?: boolean;
  loading?: boolean;
  placeholder?: string;
  minLength?: number;
  maxLength?: number;
  onCancel: () => void;
  onSubmit: (reason: string) => void;
}

interface ReasonForm {
  reason: string;
}

/**
 * 敏感操作二次确认 + 必填理由（默认 5..500 字符）。
 * 理由随请求提交，由后端写入审计日志。
 */
export function SensitiveActionModal({
  open,
  title,
  description,
  auditHint = "理由将随请求提交并写入审计日志。",
  confirmText = "确认",
  danger = false,
  loading = false,
  placeholder = "请填写操作理由（5-500 字）",
  minLength = 5,
  maxLength = 500,
  onCancel,
  onSubmit,
}: SensitiveActionModalProps) {
  const [form] = Form.useForm<ReasonForm>();

  useEffect(() => {
    if (open) form.resetFields();
  }, [open, form]);

  function submit() {
    void form.validateFields().then((values) => {
      const reason = values.reason.trim();
      if (reason.length < minLength) {
        form.setFields([{ name: "reason", errors: [`理由至少 ${minLength} 个字符`] }]);
        return;
      }
      onSubmit(reason);
    });
  }

  return (
    <Modal
      open={open}
      title={title}
      okText={confirmText}
      cancelText="取消"
      okButtonProps={{ danger, loading }}
      onOk={submit}
      onCancel={onCancel}
    >
      <Alert type="warning" showIcon style={{ marginBottom: 16 }} message="该操作不可撤销，请确认后提交。" />
      {description ? <Typography.Paragraph>{description}</Typography.Paragraph> : null}
      <Form form={form} layout="vertical" preserve={false}>
        <Form.Item
          name="reason"
          label="操作理由"
          rules={[
            { required: true, whitespace: true, message: "请填写操作理由" },
            { min: minLength, message: `理由至少 ${minLength} 个字符` },
            { max: maxLength, message: `理由最多 ${maxLength} 个字符` },
          ]}
        >
          <Input.TextArea rows={4} maxLength={maxLength} showCount placeholder={placeholder} />
        </Form.Item>
      </Form>
      <Typography.Text type="secondary">{auditHint}</Typography.Text>
    </Modal>
  );
}
