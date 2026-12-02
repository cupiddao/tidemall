import { useQuery } from "@tanstack/react-query";
import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { ProductCard } from "../components/ProductCard";
import {
  fetchCategories,
  fetchProducts,
  toUiProduct,
  type CategoryNode,
  type UiProduct,
} from "../lib/catalog";
import { categories as mockCategories, products as mockProducts } from "../mock";

function leafCategories(nodes: CategoryNode[]): CategoryNode[] {
  const leaves: CategoryNode[] = [];
  const walk = (list: CategoryNode[]) => {
    for (const node of list) {
      if (node.children.length) {
        walk(node.children);
      } else {
        leaves.push(node);
      }
    }
  };
  walk(nodes);
  return leaves;
}

const fallbackProducts: UiProduct[] = mockProducts.map((product) => ({
  id: product.id,
  title: product.title,
  priceMinor: product.priceMinor,
  originalPriceMinor: product.originalPriceMinor,
  coverEmoji: product.cover,
  merchant: product.merchant,
  tag: product.tag,
}));

export default function Category() {
  const [searchParams] = useSearchParams();
  const [selectedId, setSelectedId] = useState<string | null>(searchParams.get("categoryId"));
  const categoryQuery = useQuery({ queryKey: ["catalog", "categories"], queryFn: fetchCategories });
  const leaves = leafCategories(categoryQuery.data ?? []);
  const active = leaves.find((item) => item.id === selectedId) ?? leaves[0];
  const productQuery = useQuery({
    queryKey: ["catalog", "products", { categoryId: active?.id }],
    queryFn: () => fetchProducts({ categoryId: active?.id, size: 30 }),
    enabled: Boolean(active?.id),
  });

  const fallbackMode = !categoryQuery.isLoading && leaves.length === 0;
  const products = productQuery.data?.items.length
    ? productQuery.data.items.map(toUiProduct)
    : fallbackMode
      ? fallbackProducts
      : [];

  return (
    <div className="flex min-h-screen bg-white">
      <aside className="w-24 shrink-0 bg-[var(--bg-page)]">
        {fallbackMode
          ? mockCategories.map((name) => (
              <button
                key={name}
                type="button"
                className={`block w-full py-4 text-center text-[13px] ${
                  name === mockCategories[0] ? "bg-white font-semibold text-brand" : "text-[var(--text-2)]"
                }`}
              >
                {name}
              </button>
            ))
          : leaves.map((category) => (
              <button
                key={category.id}
                type="button"
                onClick={() => setSelectedId(category.id)}
                className={`block w-full py-4 text-center text-[13px] ${
                  active?.id === category.id ? "bg-white font-semibold text-brand" : "text-[var(--text-2)]"
                }`}
              >
                {category.name}
              </button>
            ))}
        {categoryQuery.isLoading ? (
          <p className="p-3 text-center text-[11px] text-[var(--text-3)]">加载中…</p>
        ) : null}
      </aside>
      <main className="flex-1 p-3">
        <h2 className="mb-3 flex items-center justify-between text-sm font-semibold">
          <span>{fallbackMode ? mockCategories[0] : (active?.name ?? "分类")} · 热门</span>
          <Link to="/search" className="text-[11px] font-normal text-brand">
            搜索
          </Link>
        </h2>
        {productQuery.isLoading && !fallbackMode ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">加载中…</p>
        ) : products.length === 0 ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">该分类暂无商品</p>
        ) : (
          <div className="grid grid-cols-2 gap-2">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </main>
    </div>
  );
}
