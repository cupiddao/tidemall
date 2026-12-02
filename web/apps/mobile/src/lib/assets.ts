const cdnBase = (import.meta.env.VITE_CDN_BASE_URL ?? "").replace(/\/+$/, "");

export function assetUrl(value?: string | null): string | undefined {
  if (!value) return undefined;
  if (!cdnBase || /^(https?:|data:|blob:)/.test(value)) return value;
  return `${cdnBase}${value.startsWith("/") ? value : `/${value}`}`;
}
