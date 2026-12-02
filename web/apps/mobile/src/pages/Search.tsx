import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { ProductCard } from "../components/ProductCard";
import { fetchProducts, toUiProduct } from "../lib/catalog";

export default function Search() {
  const [input, setInput] = useState("");
  const [keyword, setKeyword] = useState("");
  const query = useQuery({
    queryKey: ["catalog", "search", { keyword }],
    queryFn: () => fetchProducts({ keyword, size: 30 }),
    enabled: keyword.length > 0,
  });

  return (
    <div className="min-h-screen bg-white">
      <form
        className="sticky top-0 z-10 flex items-center gap-2 bg-white px-3 py-3"
        onSubmit={(event) => {
          event.preventDefault();
          setKeyword(input.trim());
        }}
      >
        <input
          value={input}
          onChange={(event) => setInput(event.target.value)}
          placeholder="搜索商品"
          className="flex-1 rounded-full bg-[var(--bg-page)] px-4 py-2 text-sm outline-none"
          autoFocus
        />
        <button type="submit" className="rounded-full bg-brand px-4 py-2 text-sm font-medium text-white">
          搜索
        </button>
      </form>

      <section className="px-3">
        {keyword.length === 0 ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">输入关键词查找商品</p>
        ) : query.isLoading ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">搜索中…</p>
        ) : query.isError ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">搜索失败，请稍后重试</p>
        ) : !query.data?.items.length ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">没有找到「{keyword}」相关商品</p>
        ) : (
          <>
            <p className="mb-2 text-[11px] text-[var(--text-3)]">共 {query.data.total} 件商品</p>
            <div className="columns-2 gap-2">
              {query.data.items.map((item) => (
                <ProductCard key={item.id} product={toUiProduct(item)} />
              ))}
            </div>
          </>
        )}
      </section>
    </div>
  );
}
