import { useRef, useState } from "react";
import { UploadOutlined } from "@ant-design/icons";
import { Button, Input, Space, Typography, message } from "antd";
import { uploadMedia } from "../lib/api";

/** 与后端 StorageService 的 5MB 上限保持一致。 */
export const MAX_IMAGE_BYTES = 5 * 1024 * 1024;

export function validateImageFile(file: File): string | null {
  if (file.size === 0) return "文件为空，请重新选择";
  if (file.size > MAX_IMAGE_BYTES) {
    return `图片不能超过 5MB（当前 ${(file.size / 1024 / 1024).toFixed(2)}MB）`;
  }
  if (!file.type.startsWith("image/")) {
    return `仅支持图片文件，当前类型为 ${file.type || "未知"}`;
  }
  if (file.type === "image/svg+xml") {
    return "出于安全考虑不支持 SVG，请使用 PNG / JPEG / WebP";
  }
  return null;
}

export interface ImageUploadFieldProps {
  value?: string | null;
  onChange?: (value: string) => void;
  merchantId: string;
  disabled?: boolean;
  placeholder?: string;
}

/**
 * 受 Form.Item 控制的图片地址输入 + 上传按钮。
 * 上传走 POST /media（multipart，字段 `file`），成功后用返回的 url 覆盖当前值；
 * 后端错误（如 MinIO 未启用）原样提示，不做静默降级。
 */
export function ImageUploadField({
  value,
  onChange,
  merchantId,
  disabled,
  placeholder = "https://... 或上传后自动回填",
}: ImageUploadFieldProps) {
  const fileInputRef = useRef<HTMLInputElement>(null);
  const [uploading, setUploading] = useState(false);

  async function handleFile(file: File | undefined) {
    if (!file) return;
    const invalid = validateImageFile(file);
    if (invalid) {
      message.error(invalid);
      if (fileInputRef.current) fileInputRef.current.value = "";
      return;
    }
    setUploading(true);
    try {
      const formData = new FormData();
      formData.append("file", file, file.name);
      const stored = await uploadMedia(merchantId, formData);
      if (!stored.url) throw new Error("上传接口未返回 url 字段");
      onChange?.(stored.url);
      message.success("图片已上传");
    } catch (cause) {
      message.error({
        content: cause instanceof Error ? cause.message : "图片上传失败",
        duration: 6,
      });
    } finally {
      setUploading(false);
      if (fileInputRef.current) fileInputRef.current.value = "";
    }
  }

  return (
    <div>
      <Space.Compact style={{ width: "100%" }}>
        <Input
          value={value ?? ""}
          onChange={(event) => onChange?.(event.target.value)}
          maxLength={512}
          disabled={disabled}
          placeholder={placeholder}
          allowClear
        />
        <Button
          icon={<UploadOutlined />}
          loading={uploading}
          disabled={disabled}
          onClick={() => fileInputRef.current?.click()}
        >
          上传
        </Button>
      </Space.Compact>
      <input
        ref={fileInputRef}
        type="file"
        accept="image/*"
        style={{ display: "none" }}
        onChange={(event) => void handleFile(event.target.files?.[0])}
      />
      {value ? (
        <img
          src={value}
          alt="图片预览"
          style={{
            marginTop: 8,
            height: 72,
            borderRadius: 8,
            border: "1px solid #f0f0f0",
            objectFit: "cover",
          }}
        />
      ) : null}
      <Typography.Text type="secondary" style={{ display: "block", fontSize: 12, marginTop: 4 }}>
        PNG / JPEG / WebP，≤ 5MB；上传成功后自动回填地址
      </Typography.Text>
    </div>
  );
}
