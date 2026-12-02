import { api } from "./api";

export type MerchantType = "INDIVIDUAL" | "COMPANY";
export type MerchantStatus = "PENDING" | "ACTIVE" | "SUSPENDED" | "REJECTED";

export interface MerchantApplication {
  id: string;
  ownerUserId: string;
  name: string;
  slug: string;
  type: MerchantType;
  status: MerchantStatus;
  commissionBps: number;
  payoutAddress: string;
  contactName: string | null;
  contactPhone: string | null;
  reviewNote: string | null;
  createdAt: string;
  updatedAt: string;
}

export interface MerchantApplicationInput {
  name: string;
  slug: string;
  type: MerchantType;
  payoutAddress: string;
  contactName?: string;
  contactPhone?: string;
  kyc?: Record<string, unknown>;
}

export function getMerchantApplication(): Promise<MerchantApplication | null> {
  return api.get<MerchantApplication | null>("/merchant-application");
}

export function applyMerchant(input: MerchantApplicationInput): Promise<MerchantApplication> {
  return api.post<MerchantApplication>("/merchant-application", input);
}
