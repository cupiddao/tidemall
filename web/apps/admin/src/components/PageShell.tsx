import type { ReactNode } from "react";
import { Breadcrumb, Space, Typography } from "antd";

export interface PageShellProps {
  title: string;
  description?: ReactNode;
  breadcrumb?: string[];
  extra?: ReactNode;
  children: ReactNode;
}

/** PageContainer 风格：面包屑 + 标题 + 描述 + 右侧操作区。 */
export function PageShell({ title, description, breadcrumb = [], extra, children }: PageShellProps) {
  const items = ["平台后台", ...breadcrumb].map((label) => ({ title: label }));
  return (
    <div>
      <Breadcrumb items={items} style={{ marginBottom: 12 }} />
      <div
        style={{
          display: "flex",
          alignItems: "flex-start",
          justifyContent: "space-between",
          gap: 16,
          marginBottom: 16,
        }}
      >
        <div>
          <Typography.Title level={4} style={{ margin: 0 }}>
            {title}
          </Typography.Title>
          {description ? (
            <Typography.Paragraph type="secondary" style={{ margin: "8px 0 0" }}>
              {description}
            </Typography.Paragraph>
          ) : null}
        </div>
        {extra ? <Space>{extra}</Space> : null}
      </div>
      {children}
    </div>
  );
}
