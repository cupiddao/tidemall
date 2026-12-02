import { api } from "./api";

/** 被邀请人（仅展示昵称/脱敏展示名与绑定时间，不含任何账号标识）。 */
export interface InviteeView {
  displayName: string;
  invitedAt: string;
}

/** GET /referral — 当前用户自己的邀请码、已邀请人数与最近 50 位被邀请人。 */
export interface ReferralView {
  inviteCode: string;
  invitedCount: number;
  invitees: InviteeView[];
}

/** 邀请码允许 4-16 位大写字母或数字（空串表示不填）。 */
const INVITE_CODE_PATTERN = /^[0-9A-Z]{4,16}$/;

/**
 * 统一邀请码的输入形式：去掉首尾空白并转大写。调用方（注册/钱包登录/链接
 * 预填）都必须先经过这里，避免 `a1b2` 与 `A1B2` 被后端当成两个码。
 */
export function normalizeInviteCode(raw: string): string {
  return raw.trim().toUpperCase();
}

/**
 * 校验邀请码格式。空串是合法输入，表示用户没有填写邀请码；非空时必须是
 * 4-16 位字母或数字（归一化后再判断，因此大小写/首尾空白不影响结果）。
 */
export function isValidInviteCodeFormat(raw: string): boolean {
  const code = normalizeInviteCode(raw);
  return code === "" || INVITE_CODE_PATTERN.test(code);
}

/** GET /referral — 需登录，返回本人的邀请码与邀请记录。 */
export function fetchReferral(): Promise<ReferralView> {
  return api.get<ReferralView>("/referral");
}
