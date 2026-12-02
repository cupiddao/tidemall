import { describe, expect, it } from "vitest";
import { isValidInviteCodeFormat, normalizeInviteCode } from "./referral";

describe("normalizeInviteCode", () => {
  it("trims surrounding whitespace and upper-cases the code", () => {
    expect(normalizeInviteCode("  a1b2c3d4e5 ")).toBe("A1B2C3D4E5");
    expect(normalizeInviteCode("ab12")).toBe("AB12");
  });

  it("keeps an empty string when the user leaves the field blank", () => {
    expect(normalizeInviteCode("")).toBe("");
    expect(normalizeInviteCode("   ")).toBe("");
  });
});

describe("isValidInviteCodeFormat", () => {
  it("accepts 4-16 alphanumerics (already normalized) and empty as 'not filled'", () => {
    expect(isValidInviteCodeFormat("A1B2")).toBe(true);
    expect(isValidInviteCodeFormat("a1b2c3d4e5")).toBe(true);
    expect(isValidInviteCodeFormat("A".repeat(16))).toBe(true);
    expect(isValidInviteCodeFormat("  ab12  ")).toBe(true);
    expect(isValidInviteCodeFormat("")).toBe(true);
  });

  it("rejects too short, too long or non-alphanumeric codes", () => {
    expect(isValidInviteCodeFormat("ABC")).toBe(false);
    expect(isValidInviteCodeFormat("A".repeat(17))).toBe(false);
    expect(isValidInviteCodeFormat("AB-12")).toBe(false);
    expect(isValidInviteCodeFormat("邀请码")).toBe(false);
  });
});
