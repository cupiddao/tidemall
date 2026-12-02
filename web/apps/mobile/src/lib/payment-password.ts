import { api } from "./api";

/**
 * 支付密码状态。`lockedUntil` 是 ISO 时间，未锁定时为 `null`。
 * 锁定期间修改密码会返回 423，设置接口不会返回锁定态。
 */
export interface PaymentPasswordStatus {
  set: boolean;
  locked: boolean;
  lockedUntil: string | null;
}

/** 支付密码固定为 6 位数字，前后端使用同一规则。 */
export function isValidPaymentPassword(value: string): boolean {
  return /^\d{6}$/.test(value);
}

/** GET /payment-password — 查询是否已设置 / 是否被锁定。 */
export function fetchPaymentPasswordStatus(): Promise<PaymentPasswordStatus> {
  return api.get<PaymentPasswordStatus>("/payment-password");
}

/** POST /payment-password — 首次设置（已设置过会返回 409）。 */
export function setPaymentPassword(password: string): Promise<void> {
  return api.post<void>("/payment-password", { password });
}

/** PUT /payment-password — 修改（原密码错误 401、连续错误过多 423）。 */
export function changePaymentPassword(oldPassword: string, newPassword: string): Promise<void> {
  return api.put<void>("/payment-password", { oldPassword, newPassword });
}
