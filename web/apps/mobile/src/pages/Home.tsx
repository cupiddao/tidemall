import { useState } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useQuery } from "@tanstack/react-query";
import { APP_ROUTES } from "../components/appRoutes";
import { ProductCard } from "../components/ProductCard";
import { fetchCategories, fetchProducts, toUiProduct } from "../lib/catalog";
import { useSessionToken } from "../lib/session";

function SearchIcon() {
  return (
    <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
      <circle cx="10.5" cy="10.5" r="6.5" />
      <path d="m16 16 4.2 4.2" strokeLinecap="round" />
    </svg>
  );
}

export default function Home() {
  const token = useSessionToken();
  const navigate = useNavigate();
  const [keyword, setKeyword] = useState("");
  const categoryQuery = useQuery({ queryKey: ["catalog", "categories"], queryFn: fetchCategories });
  const productsQuery = useQuery({
    queryKey: ["catalog", "products", "home"],
    queryFn: () => fetchProducts({ page: 1, size: 20 }),
  });
  const categories = (categoryQuery.data ?? []).filter((item) => item.status === "ACTIVE").slice(0, 10);
  const products = (productsQuery.data?.items ?? []).map(toUiProduct);

  function submitSearch() {
    const value = keyword.trim();
    navigate(value ? `/search?keyword=${encodeURIComponent(value)}` : "/search");
  }

  return (
    <div className="px-3 pb-28 pt-4">
      <header className="flex items-center gap-2">
        <div className="flex min-w-0 flex-1 items-center gap-2 rounded-full bg-white px-3 py-2.5 shadow-[var(--shadow-card)]">
          <span className="text-[var(--text-3)]">
            <SearchIcon />
          </span>
          <input
            value={keyword}
            onChange={(event) => setKeyword(event.target.value)}
            onKeyDown={(event) => {
              if (event.key === "Enter") submitSearch();
            }}
            placeholder="搜索商品"
            className="min-w-0 flex-1 bg-transparent text-sm outline-none placeholder:text-[var(--text-3)]"
          />
          <button
            type="button"
            onClick={submitSearch}
            className="shrink-0 rounded-full bg-brand-gradient px-3 py-1 text-[11px] font-semibold text-white"
          >
            搜索
          </button>
        </div>
        {!token ? (
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.home }}
            className="shrink-0 rounded-full bg-white px-3 py-2 text-[11px] font-semibold text-brand shadow-[var(--shadow-card)]"
          >
            登录
          </Link>
        ) : null}
      </header>

      {categories.length ? (
        <nav className="no-scrollbar mt-3 flex gap-2 overflow-x-auto pb-1">
          {categories.map((category) => (
            <Link
              key={category.id}
              to={`/category?categoryId=${category.id}`}
              className="shrink-0 rounded-full bg-white px-3 py-1.5 text-[11px] text-[var(--text-2)] shadow-[var(--shadow-card)]"
            >
              {category.name}
            </Link>
          ))}
        </nav>
      ) : null}

      <section className="mt-4">
        <div className="mb-2 flex items-end justify-between px-1">
          <h2 className="text-[15px] font-bold tracking-tight text-[var(--text-1)]">全部商品</h2>
          <span className="text-[11px] text-[var(--text-3)]">
            {productsQuery.data?.total ?? 0} 件
          </span>
        </div>
        {productsQuery.isLoading ? (
          <div className="grid grid-cols-2 gap-2.5">
            {Array.from({ length: 6 }).map((_, index) => (
              <div key={index} className="h-56 animate-pulse rounded-[16px] bg-white/70" />
            ))}
          </div>
        ) : productsQuery.isError ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">商品加载失败，请稍后重试</p>
        ) : !products.length ? (
          <p className="py-10 text-center text-sm text-[var(--text-3)]">暂无商品</p>
        ) : (
          <div className="grid grid-cols-2 gap-2.5">
            {products.map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </section>
    </div>
  );
}
