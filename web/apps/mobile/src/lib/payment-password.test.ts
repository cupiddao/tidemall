import { describe, expect, it } from "vitest";
import { isValidPaymentPassword } from "./payment-password";

describe("isValidPaymentPassword", () => {
  it("accepts exactly six ASCII digits", () => {
    expect(isValidPaymentPassword("123456")).toBe(true);
    expect(isValidPaymentPassword("000000")).toBe(true);
  });

  it("rejects wrong length, non-digits and padded input", () => {
    for (const value of ["", "12345", "1234567", "12345a", "123 456", " 123456", "１２３４５６"]) {
      expect(isValidPaymentPassword(value), value).toBe(false);
    }
  });
});
