import { describe, expect, it, vi } from "vitest";
import {
  applyCartCleanup,
  cartCleanupFor,
  planCartCleanup,
  type CartItemView,
  type CartView,
} from "./shop";

function cartItem(
  overrides: Partial<CartItemView> & Pick<CartItemView, "id" | "skuId" | "qty">,
): CartItemView {
  const qty = overrides.qty;
  return {
    spuId: "spu-1",
    merchantId: "merchant-1",
    spuTitle: "商品",
    skuTitle: "默认规格",
    skuAttrs: {},
    imageUrl: null,
    priceMinor: 100,
    selected: true,
    available: true,
    unavailableReason: null,
    amountMinor: 100 * qty,
    ...overrides,
  };
}

function cartOf(...items: CartItemView[]): CartView {
  return {
    buyerId: "buyer-1",
    items,
    selectedSubtotalMinor: items
      .filter((item) => item.selected)
      .reduce((sum, item) => sum + item.amountMinor, 0),
    totalQuantity: items.reduce((sum, item) => sum + item.qty, 0),
  };
}

describe("planCartCleanup", () => {
  it("deducts only the ordered quantity from the matching cart row", () => {
    const cart = cartOf(cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }));

    expect(planCartCleanup(cart, [{ skuId: "sku-1", qty: 2 }])).toEqual([
      { action: "setQty", itemId: "item-1", qty: 1 },
    ]);
  });

  it("removes the row only when the ordered quantity consumes it", () => {
    const cart = cartOf(cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }));

    expect(planCartCleanup(cart, [{ skuId: "sku-1", qty: 3 }])).toEqual([
      { action: "remove", itemId: "item-1" },
    ]);
    expect(planCartCleanup(cart, [{ skuId: "sku-1", qty: 4 }])).toEqual([
      { action: "remove", itemId: "item-1" },
    ]);
  });

  it("leaves unrelated cart rows alone", () => {
    const cart = cartOf(
      cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }),
      cartItem({ id: "item-2", skuId: "sku-2", qty: 2 }),
    );

    expect(planCartCleanup(cart, [{ skuId: "sku-1", qty: 1 }])).toEqual([
      { action: "setQty", itemId: "item-1", qty: 2 },
    ]);
  });

  it("is a no-op for an empty cart or empty lines", () => {
    const cart = cartOf(cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }));

    expect(planCartCleanup(null, [{ skuId: "sku-1", qty: 1 }])).toEqual([]);
    expect(planCartCleanup(cart, [])).toEqual([]);
    expect(planCartCleanup(cart, [{ skuId: "sku-1", qty: 0 }])).toEqual([]);
  });
});

describe("cartCleanupFor", () => {
  it("never touches the cart for a buy-now checkout", () => {
    const cart = cartOf(cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }));

    expect(cartCleanupFor("buyNow", cart, [{ skuId: "sku-1", qty: 1 }])).toEqual([]);
  });

  it("deducts the ordered quantity for a cart checkout", () => {
    const cart = cartOf(cartItem({ id: "item-1", skuId: "sku-1", qty: 3 }));

    expect(cartCleanupFor("cart", cart, [{ skuId: "sku-1", qty: 2 }])).toEqual([
      { action: "setQty", itemId: "item-1", qty: 1 },
    ]);
  });
});

describe("applyCartCleanup", () => {
  it("executes steps through the injected cart API", async () => {
    const removeItem = vi.fn(async () => cartOf());
    const updateQty = vi.fn(async () => cartOf());

    await applyCartCleanup(
      [
        { action: "setQty", itemId: "item-1", qty: 1 },
        { action: "remove", itemId: "item-2" },
      ],
      { removeItem, updateQty },
    );

    expect(updateQty).toHaveBeenCalledWith("item-1", 1);
    expect(removeItem).toHaveBeenCalledWith("item-2");
  });

  it("keeps going when one cart call fails (order already exists)", async () => {
    const view = cartOf();
    const removeItem = vi.fn(async () => view);
    const updateQty = vi.fn(async () => {
      throw new Error("cart down");
    });

    await expect(
      applyCartCleanup(
        [
          { action: "remove", itemId: "item-2" },
          { action: "setQty", itemId: "item-1", qty: 1 },
        ],
        { removeItem, updateQty },
      ),
    ).resolves.toBe(view);

    expect(updateQty).toHaveBeenCalledWith("item-1", 1);
    expect(removeItem).toHaveBeenCalledWith("item-2");
  });
});
