import { Link } from "react-router-dom";
import { formatUsdt } from "@tidemall/shared";
import type { UiProduct } from "../lib/catalog";
import { assetUrl } from "../lib/assets";

export function ProductCard({ product }: { product: UiProduct }) {
  return (
    <Link
      to={`/product/${product.id}`}
      className="block overflow-hidden rounded-[14px] bg-white shadow-[var(--shadow-card)] transition-transform duration-200 active:scale-[0.985]"
    >
      <div className="relative flex aspect-square items-center justify-center overflow-hidden bg-gradient-to-br from-[#fff1ea] via-[#fff8f2] to-[#ffe5ec]">
        {product.coverUrl ? (
          <img
            src={assetUrl(product.coverUrl)}
            alt={product.title}
            className="h-full w-full object-cover"
            loading="lazy"
          />
        ) : (
          <span className="text-[52px] drop-shadow-[0_8px_14px_rgba(120,40,20,0.12)]">
            {product.coverEmoji ?? "🛍️"}
          </span>
        )}
        {product.tag ? (
          <span className="absolute left-0 top-2 rounded-r-[10px] bg-brand-gradient-wide px-2 py-0.5 text-[10px] font-semibold text-white shadow-sm">
            {product.tag}
          </span>
        ) : null}
        <span className="absolute right-2 top-2 rounded-full bg-white/80 px-1.5 py-0.5 text-[9px] font-medium text-[var(--text-3)] backdrop-blur-sm">
          自营
        </span>
      </div>

      <div className="p-2.5">
        <p className="line-clamp-2 min-h-[38px] text-[13.5px] font-medium leading-[19px] text-[var(--text-1)]">
          {product.title}
        </p>
        <div className="mt-1.5 flex items-baseline gap-1">
          <span className="font-num text-[17px] font-extrabold leading-none text-price">
            {formatUsdt(product.priceMinor)}
          </span>
          {product.originalPriceMinor && product.originalPriceMinor > product.priceMinor ? (
            <span className="font-num text-[10px] text-[var(--text-4)] line-through">
              {formatUsdt(product.originalPriceMinor)}
            </span>
          ) : null}
        </div>
        <div className="mt-1.5 flex items-center justify-between gap-2 text-[10px] text-[var(--text-3)]">
          <span className="line-clamp-1">{product.merchant ?? "平台认证商户"}</span>
          <span className="shrink-0 rounded bg-[var(--brand-soft)] px-1.5 py-0.5 text-[9px] text-brand">USDT</span>
        </div>
      </div>
    </Link>
  );
}
