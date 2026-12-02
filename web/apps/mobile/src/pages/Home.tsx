import { useQuery } from "@tanstack/react-query";
import { Link } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import { APP_ROUTES } from "../components/appRoutes";
import { ProductCard } from "../components/ProductCard";
import { WalletButton } from "../components/WalletButton";
import {
  fetchCategories,
  fetchHome,
  toUiProduct,
  type CouponView,
  type HomeFloor,
  type ProductSummary,
} from "../lib/catalog";
import { categories, products } from "../mock";
import type { UiProduct } from "../lib/catalog";
import { useSessionToken } from "../lib/session";
import { assetUrl } from "../lib/assets";

const fallbackProducts: UiProduct[] = products.map((product) => ({
  id: product.id,
  title: product.title,
  priceMinor: product.priceMinor,
  originalPriceMinor: product.originalPriceMinor,
  coverEmoji: product.cover,
  merchant: product.merchant,
  tag: product.tag,
}));

const CATEGORY_EMOJI: Record<string, string> = {
  数码: "📱",
  美妆: "💄",
  服饰: "👗",
  家居: "🛋️",
  食品: "🍎",
  母婴: "🧸",
  运动: "🏃",
  图书: "📚",
  汽车: "🚗",
  更多: "⋯",
};

const CATEGORY_TONES = [
  "from-[#fff0e8] to-[#ffe4d9]",
  "from-[#ffeaf1] to-[#ffd9e4]",
  "from-[#eef4ff] to-[#dce8ff]",
  "from-[#eafaf3] to-[#d5f4e7]",
  "from-[#fff8df] to-[#ffefbd]",
  "from-[#f4efff] to-[#e9ddff]",
  "from-[#eaf8ff] to-[#d4efff]",
  "from-[#fff0df] to-[#ffe1ba]",
  "from-[#f1f2f6] to-[#e4e6ed]",
  "from-[#f6f7fa] to-[#eceef3]",
];

function toUi(item: ProductSummary): UiProduct {
  return toUiProduct(item);
}

function SearchIcon() {
  return (
    <svg viewBox="0 0 24 24" className="h-4 w-4" fill="none" stroke="currentColor" strokeWidth="2">
      <circle cx="10.5" cy="10.5" r="6.5" />
      <path d="m16 16 4.2 4.2" strokeLinecap="round" />
    </svg>
  );
}

function SectionTitle({ title, subtitle }: { title: string; subtitle?: string }) {
  return (
    <div className="mb-2.5 flex items-end justify-between">
      <div className="flex items-start gap-2">
        <span className="mt-1.5 h-4 w-1 rounded-full bg-brand-gradient" />
        <div>
          <h2 className="text-[15px] font-bold tracking-tight text-[var(--text-1)]">{title}</h2>
          {subtitle ? <p className="mt-0.5 text-[11px] text-[var(--text-3)]">{subtitle}</p> : null}
        </div>
      </div>
    </div>
  );
}

export default function Home() {
  const token = useSessionToken();
  const homeQuery = useQuery({ queryKey: ["marketing", "home"], queryFn: fetchHome });
  const categoryQuery = useQuery({ queryKey: ["catalog", "categories"], queryFn: fetchCategories });
  const home = homeQuery.data;

  const apiCategories = categoryQuery.data?.length
    ? categoryQuery.data.slice(0, 10).map((category) => ({ id: category.id, name: category.name }))
    : [];
  const categoryNames = new Set(apiCategories.map((category) => category.name));
  const navCategories =
    apiCategories.length >= 5
      ? apiCategories
      : [
          ...apiCategories,
          ...categories
            .filter((name) => !categoryNames.has(name))
            .map((name) => ({ id: null, name })),
        ].slice(0, 10);
  const recommended = home?.recommended.length ? home.recommended.map(toUi) : fallbackProducts;
  const flashSale = home?.flashSales[0];

  if (homeQuery.isLoading && !home) {
    return (
      <div>
        <div className="h-64 animate-pulse rounded-b-[28px] bg-[linear-gradient(160deg,#ffd4c7,#ffc2cf)]" />
        <div className="mx-3 -mt-4 h-28 animate-pulse rounded-[18px] bg-white/80" />
        <div className="mx-3 mt-3 h-28 animate-pulse rounded-[18px] bg-white/70" />
        <div className="mx-3 mt-3 h-48 animate-pulse rounded-[18px] bg-white/70" />
        <div className="mx-3 mt-3 grid grid-cols-2 gap-2.5">
          <div className="h-56 animate-pulse rounded-[14px] bg-white/70" />
          <div className="h-56 animate-pulse rounded-[14px] bg-white/70" />
        </div>
      </div>
    );
  }

  return (
    <div className="rise-in">
      <section className="relative overflow-hidden rounded-b-[28px] bg-[linear-gradient(160deg,#ff7a3d_0%,#ff3d5a_100%)] pb-5 text-white shadow-[0_18px_36px_rgba(255,77,46,0.18)]">
        <span className="pointer-events-none absolute -right-16 -top-24 h-64 w-64 rounded-full bg-white/15 blur-2xl" />
        <span className="pointer-events-none absolute -bottom-20 -left-16 h-52 w-52 rounded-full bg-white/10 blur-2xl" />

        <header className="relative px-4 pt-4">
          <div className="flex items-center gap-2.5">
            <span className="flex h-9 w-9 items-center justify-center rounded-[11px] bg-white text-[18px] font-black text-brand shadow-[0_8px_18px_rgba(120,20,0,0.18)]">
              潮
            </span>
            <div className="min-w-0 flex-1">
              <p className="text-[17px] font-bold tracking-[1px]">潮汐集市</p>
              <p className="text-[9px] uppercase tracking-[0.28em] text-white/70">TIDE SELECT</p>
            </div>
            {!token ? (
              <Link
                to={APP_ROUTES.login}
                state={{ from: APP_ROUTES.home }}
                className="shrink-0 rounded-full bg-white/95 px-3 py-1.5 text-[12px] font-semibold text-brand shadow-[0_6px_14px_rgba(120,20,0,0.16)] active:scale-[0.98]"
              >
                登录 / 注册
              </Link>
            ) : null}
            <WalletButton compact />
          </div>

          <Link
            to="/search"
            className="mt-3 flex h-10 items-center rounded-full bg-white/95 px-2.5 text-[var(--text-2)] shadow-[0_8px_22px_rgba(110,20,0,0.16)] active:scale-[0.99]"
          >
            <span className="text-[var(--text-2)]">
              <SearchIcon />
            </span>
            <span className="ml-2 flex-1 truncate text-[13px] text-[var(--text-3)]">搜索 商品 / 店铺</span>
            <span className="rounded-full bg-brand-gradient-wide px-3.5 py-1.5 text-[12px] font-semibold text-white">
              搜索
            </span>
          </Link>
        </header>

        {home?.banners.length ? (
          <div className="no-scrollbar mt-4 flex snap-x snap-mandatory gap-3 overflow-x-auto px-4 pb-1">
            {home.banners.slice(0, 3).map((banner, index) => (
              <Link
                key={banner.id}
                to={banner.linkValue ?? "/search"}
                className="relative block aspect-[2.18] w-full shrink-0 snap-center overflow-hidden rounded-[16px] bg-white/15 shadow-[0_12px_26px_rgba(80,10,0,0.22)]"
              >
                <img
                  src={assetUrl(banner.imageUrl)}
                  alt={banner.title}
                  loading="lazy"
                  className="h-full w-full object-cover"
                />
                <span className="absolute inset-0 bg-[linear-gradient(90deg,rgba(20,6,0,0.36)_0%,rgba(20,6,0,0.08)_55%,transparent_100%)]" />
                <div className="absolute inset-y-0 left-4 flex max-w-[75%] flex-col justify-center text-white">
                  <span className="w-fit rounded bg-white/25 px-1.5 py-0.5 text-[10px] backdrop-blur-sm">
                    限时活动
                  </span>
                  <span className="mt-1.5 line-clamp-2 text-[22px] font-extrabold leading-tight tracking-wide [text-shadow:0_2px_10px_rgba(0,0,0,0.22)]">
                    {banner.title}
                  </span>
                  <span className="mt-2 w-fit rounded-[10px] bg-white px-2.5 py-1 text-[11px] font-semibold text-[var(--text-1)]">
                    立即查看 ›
                  </span>
                </div>
                <span className="absolute bottom-2.5 right-3 rounded-full bg-black/20 px-2 py-0.5 text-[10px] text-white backdrop-blur-sm">
                  {index + 1} / {Math.min(home.banners.length, 3)}
                </span>
              </Link>
            ))}
          </div>
        ) : null}
      </section>

      <nav className="relative z-10 mx-3 -mt-3 grid grid-cols-5 gap-x-1 gap-y-4 rounded-[18px] bg-white px-2 py-4 shadow-[var(--shadow-soft)]">
        {navCategories.map((category, index) => (
          <Link
            key={category.id ?? category.name}
            to={category.id ? `/category?categoryId=${category.id}` : "/category"}
            className="flex flex-col items-center gap-1.5"
          >
            <span
              className={`flex h-[42px] w-[42px] items-center justify-center rounded-[14px] bg-gradient-to-br text-[20px] shadow-[inset_0_1px_0_rgba(255,255,255,0.7),0_4px_10px_rgba(20,20,40,0.07)] ${CATEGORY_TONES[index % CATEGORY_TONES.length]}`}
            >
              {CATEGORY_EMOJI[category.name] ?? "🛍️"}
            </span>
            <span className="line-clamp-1 text-[11.5px] text-[var(--text-2)]">{category.name}</span>
          </Link>
        ))}
      </nav>

      {home?.coupons.length ? (
        <section className="shine relative mx-3 mt-3 overflow-hidden rounded-[16px] bg-brand-gradient-wide p-3.5 text-white shadow-[0_10px_24px_rgba(255,77,46,0.18)]">
          <div className="flex items-center gap-3">
            <div className="min-w-0 flex-1">
              <p className="text-[15px] font-extrabold tracking-wide">
                新人专享 <span className="text-[#ffe14d]">好券</span>
              </p>
              <p className="mt-0.5 text-[11px] text-white/80">先领券，再下单，省得刚刚好</p>
            </div>
            <div className="flex gap-1.5">
              {home.coupons.slice(0, 3).map((coupon) => (
                <span
                  key={coupon.id}
                  className="flex h-10 min-w-[38px] items-center justify-center rounded-[7px] bg-[#fff6e0] px-1 text-[13px] font-extrabold text-[#ff2f5b]"
                >
                  {coupon.type === "PERCENT"
                    ? `${Math.round(coupon.value / 100)}%`
                    : `$${Math.round(coupon.value / 1_000_000)}`}
                </span>
              ))}
            </div>
            <Link
              to="/coupons"
              className="shrink-0 rounded-full bg-[#ffe14d] px-3 py-1.5 text-[12px] font-bold text-[#7a2300]"
            >
              去领取
            </Link>
          </div>
        </section>
      ) : null}

      {home?.coupons.length ? (
        <section className="mx-3 mt-3 rounded-[16px] bg-white p-3 shadow-[var(--shadow-card)]">
          <div className="mb-2 flex items-center justify-between">
            <h2 className="text-[14px] font-bold">领券中心</h2>
            <Link to="/coupons" className="text-[11px] text-brand">
              全部优惠券 ›
            </Link>
          </div>
          <div className="no-scrollbar flex gap-2 overflow-x-auto pb-1">
            {home.coupons.slice(0, 4).map((coupon) => (
              <Link
                key={coupon.id}
                to="/coupons"
                className="w-[118px] shrink-0 rounded-[12px] border border-dashed border-brand/30 bg-[var(--brand-soft)] p-2.5"
              >
                <p className="font-num text-[17px] font-extrabold text-price">{couponLabel(coupon)}</p>
                <p className="mt-1 line-clamp-1 text-[11px] text-[var(--text-2)]">{coupon.name}</p>
                <p className="mt-0.5 text-[10px] text-[var(--text-3)]">
                  {coupon.claimedByMe ? "已领取" : `剩 ${coupon.remaining} 张`}
                </p>
              </Link>
            ))}
          </div>
        </section>
      ) : null}

      {flashSale ? (
        <section className="mx-3 mt-3 rounded-[18px] border border-[#ffe3d7] bg-[linear-gradient(120deg,#fff4ec_0%,#fff_65%)] p-3">
          <div className="flex items-center gap-2">
            <h2 className="flex items-center gap-1 text-[16px] font-extrabold italic tracking-tight">
              <span className="text-[15px]">⚡</span>
              <span className="bg-brand-gradient-wide bg-clip-text text-transparent">限时秒杀</span>
            </h2>
            <span className="rounded-full bg-[#ffe9e2] px-2 py-0.5 text-[10px] font-semibold text-[#d93b3b]">
              距结束 {saleCountdown(flashSale.endsAt)}
            </span>
            <Link to="/search" className="ml-auto text-[11px] text-[var(--text-3)]">
              全部 ›
            </Link>
          </div>
          <div className="no-scrollbar mt-3 flex gap-3 overflow-x-auto pb-1">
            {flashSale.items.map((item) => {
              const soldPercent = Math.min(100, Math.round((item.sold / Math.max(1, item.sold + item.stock)) * 100));
              return (
                <Link key={item.skuId} to={`/product/${item.spuId}`} className="w-[88px] shrink-0">
                  <div className="relative flex h-[88px] items-center justify-center overflow-hidden rounded-[12px] bg-gradient-to-br from-[#fff0e8] to-[#ffdce5]">
                    {item.coverUrl ? (
                      <img
                        src={assetUrl(item.coverUrl)}
                        alt={item.spuTitle}
                        loading="lazy"
                        className="h-full w-full object-cover"
                      />
                    ) : (
                      <span className="text-[34px]">⚡</span>
                    )}
                    <span className="absolute bottom-0 left-0 rounded-tr-[8px] bg-brand-gradient-wide px-1.5 py-0.5 text-[9px] font-semibold text-white">
                      秒杀价
                    </span>
                  </div>
                  <p className="mt-1.5 line-clamp-1 text-[11px] text-[var(--text-1)]">{item.spuTitle}</p>
                  <p className="font-num text-[15px] font-extrabold text-price">{formatUsdt(item.salePriceMinor)}</p>
                  {item.originalPriceMinor ? (
                    <p className="font-num text-[10px] text-[var(--text-4)] line-through">
                      {formatUsdt(item.originalPriceMinor)}
                    </p>
                  ) : null}
                  <div className="mt-1 h-1 overflow-hidden rounded-full bg-[#ffe2d8]">
                    <span className="block h-full rounded-full bg-brand-gradient-wide" style={{ width: `${soldPercent}%` }} />
                  </div>
                </Link>
              );
            })}
          </div>
        </section>
      ) : null}

      {home?.floors.map((floor) => (
        <FloorSection key={floor.id} floor={floor} />
      ))}

      <section className="mt-4 px-3">
        <SectionTitle
          title={home?.floors.length ? "更多好物" : "为你推荐"}
          subtitle={homeQuery.isLoading ? "加载中…" : homeQuery.isError ? "离线示例" : "编辑精选 · USDT 计价"}
        />
        <div className="grid grid-cols-2 gap-2.5">
          {recommended.map((product) => (
            <ProductCard key={product.id} product={product} />
          ))}
        </div>
      </section>

      <p className="mt-6 text-center text-[10px] tracking-[0.2em] text-[var(--text-4)]">TIDE SELECT · 潮汐集市</p>
    </div>
  );
}

function FloorSection({ floor }: { floor: HomeFloor }) {
  if (!floor.products.length) return null;
  return (
    <section className="mt-4 px-3">
      <div className="mb-2.5 flex items-end justify-between">
        <div className="flex items-start gap-2">
          <span className="mt-1.5 h-4 w-1 rounded-full bg-brand-gradient" />
          <div>
            <h2 className="text-[15px] font-bold tracking-tight">{floor.title}</h2>
            {floor.subtitle ? <p className="mt-0.5 text-[11px] text-[var(--text-3)]">{floor.subtitle}</p> : null}
          </div>
        </div>
        <Link to="/search" className="text-[11px] text-[var(--text-3)]">
          更多 ›
        </Link>
      </div>
      <div className="grid grid-cols-2 gap-2.5">
        {floor.products.map((product) => (
          <ProductCard key={product.id} product={toUi(product)} />
        ))}
      </div>
    </section>
  );
}

function saleCountdown(endsAt: string): string {
  const remaining = new Date(endsAt).getTime() - Date.now();
  if (remaining <= 0) return "已结束";
  const minutes = Math.floor(remaining / 60_000);
  if (minutes >= 1440) {
    const days = Math.floor(minutes / 1440);
    const hours = Math.floor((minutes % 1440) / 60);
    return `${days}天${hours}小时`;
  }
  const hours = Math.floor(minutes / 60);
  return `${hours.toString().padStart(2, "0")}:${(minutes % 60).toString().padStart(2, "0")}`;
}

function couponLabel(coupon: CouponView): string {
  return coupon.type === "PERCENT"
    ? `${(coupon.value / 100).toFixed(coupon.value % 100 === 0 ? 0 : 1)}%`
    : formatUsdt(coupon.value);
}
