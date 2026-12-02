import { Tag, Tooltip, Typography } from "antd";
import type { MinorValue } from "../lib/format";
import { formatMinor, shortHash, txUrl } from "../lib/format";
import { ALL_STATUS_LABELS, STATUS_COLORS } from "../lib/status";

/** 金额单元格：兼容 number / string / bigint 的 minor 值。 */
export function AmountText({ value, strong = false }: { value: MinorValue; strong?: boolean }) {
  return (
    <Typography.Text strong={strong} style={{ fontVariantNumeric: "tabular-nums" }}>
      {formatMinor(value)}
    </Typography.Text>
  );
}

/** 链上交易哈希：展示缩略值并链接到对应网络的 BscScan。 */
export function TxLink({ hash, chainId }: { hash?: string | null; chainId?: number | null }) {
  if (!hash) return <Typography.Text type="secondary">-</Typography.Text>;
  return (
    <Tooltip title={hash}>
      <Typography.Link href={txUrl(hash, chainId)} target="_blank" rel="noreferrer">
        {shortHash(hash)}
      </Typography.Link>
    </Tooltip>
  );
}

export interface StatusTagProps {
  status?: string | null;
  labels?: Record<string, string>;
}

export function StatusTag({ status, labels }: StatusTagProps) {
  if (!status) return <Typography.Text type="secondary">-</Typography.Text>;
  const label = labels?.[status] ?? ALL_STATUS_LABELS[status] ?? status;
  return (
    <Tag color={STATUS_COLORS[status]} title={status}>
      {label}
    </Tag>
  );
}

/** 订单/商户等 UUID 只做缩略展示，完整值放在 title 中便于复制。 */
export function IdText({ value }: { value?: string | null }) {
  if (!value) return <Typography.Text type="secondary">-</Typography.Text>;
  const short = value.length > 12 ? `${value.slice(0, 8)}…${value.slice(-4)}` : value;
  return <Typography.Text title={value} copyable={{ text: value }}>{short}</Typography.Text>;
}
