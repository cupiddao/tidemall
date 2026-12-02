import { describe, expect, it } from "vitest";
import { countdown, formatUsdt, shortenAddress } from "./format";

describe("formatUsdt", () => {
  it("formats minor units with two decimals", () => {
    expect(formatUsdt(12_900_000)).toBe("$12.90");
    expect(formatUsdt(1_290_000_000)).toBe("$1,290.00");
    expect(formatUsdt(0)).toBe("$0.00");
  });

  it("keeps precision beyond two decimals when present", () => {
    expect(formatUsdt(12_345_678)).toBe("$12.345678");
  });

  it("handles negative amounts", () => {
    expect(formatUsdt(-1_500_000)).toBe("-$1.50");
  });
});

describe("shortenAddress", () => {
  it("shortens long addresses", () => {
    expect(shortenAddress("0x7a3f9c2112ab34cd56ef78901234567890abcdef")).toBe("0x7a3f…cdef");
    expect(shortenAddress(null)).toBe("");
  });
});

describe("countdown", () => {
  it("returns mm:ss and clamps at zero", () => {
    const now = new Date("2026-11-03T00:00:00Z");
    expect(countdown("2026-11-03T00:15:30Z", now)).toBe("15:30");
    expect(countdown("2026-11-02T23:59:00Z", now)).toBe("00:00");
  });
});
