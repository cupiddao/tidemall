import type { CategoryNode } from "./api";

/** 与后端 Spu.requireEditable() 一致：仅 DRAFT / REJECTED / OFF_SALE 可编辑。 */
export const PRODUCT_EDITABLE_STATUSES = ["DRAFT", "REJECTED", "OFF_SALE"] as const;

export function canEditProductStatus(status: string | null | undefined): boolean {
  return status != null && (PRODUCT_EDITABLE_STATUSES as readonly string[]).includes(status);
}

/** 列表按钮 Tooltip / 弹窗提示文案；后端 SpuStatus 只有 PENDING（即任务描述里的 PENDING_REVIEW）。 */
export function productEditBlockedReason(status: string | null | undefined): string {
  switch (status) {
    case "ON_SALE":
      return "在售商品不可编辑，请先下架";
    case "PENDING":
      return "审核中的商品不可编辑，请等待审核结果";
    default:
      return `当前状态（${status ?? "未知"}）不可编辑`;
  }
}

export function flattenCategories(nodes: CategoryNode[]): CategoryNode[] {
  return nodes.flatMap((node) => [node, ...flattenCategories(node.children ?? [])]);
}
