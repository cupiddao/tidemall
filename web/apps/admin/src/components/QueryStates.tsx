import type { ReactNode } from "react";
import { Alert, Button, Empty } from "antd";
import { AdminApiError } from "../lib/api";

/** 统一错误提示：优先展示后端 code + message。 */
export function errorText(error: unknown): string {
  if (error instanceof AdminApiError) {
    return error.message ? `${error.code}: ${error.message}` : error.code;
  }
  if (error instanceof Error) return error.message;
  return "未知错误";
}

export interface ErrorStateProps {
  error: unknown;
  onRetry?: () => void;
  title?: string;
}

export function ErrorState({ error, onRetry, title = "加载失败" }: ErrorStateProps) {
  const code = error instanceof AdminApiError ? error.code : null;
  const description = error instanceof AdminApiError ? error.message : errorText(error);
  return (
    <Alert
      type="error"
      showIcon
      message={code ? `${title}（${code}）` : title}
      description={description}
      action={
        onRetry ? (
          <Button size="small" onClick={onRetry}>
            重试
          </Button>
        ) : undefined
      }
    />
  );
}

export function EmptyState({ description = "暂无数据" }: { description?: ReactNode }) {
  return <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description={description} />;
}
