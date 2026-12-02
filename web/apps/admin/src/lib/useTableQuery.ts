import { useCallback, useEffect, useState } from "react";

export type TableFilters = Record<string, string>;

interface TableState<F extends TableFilters> {
  page: number;
  size: number;
  filters: F;
}

export interface TableQueryResult<F extends TableFilters> {
  page: number;
  size: number;
  filters: F;
  setPage: (page: number, size?: number) => void;
  setFilters: (patch: Partial<F>) => void;
  reset: () => void;
}

function readState<F extends TableFilters>(key: string, initialFilters: F, defaultSize: number): TableState<F> {
  if (typeof window === "undefined") {
    return { page: 1, size: defaultSize, filters: { ...initialFilters } };
  }
  const params = new URLSearchParams(window.location.search);
  const filters: TableFilters = { ...initialFilters };
  for (const name of Object.keys(initialFilters)) {
    const value = params.get(`${key}.${name}`);
    if (value !== null) filters[name] = value;
  }
  const page = Number.parseInt(params.get(`${key}.page`) ?? "1", 10);
  const size = Number.parseInt(params.get(`${key}.size`) ?? String(defaultSize), 10);
  return {
    page: Number.isFinite(page) && page > 0 ? page : 1,
    size: Number.isFinite(size) && size > 0 ? size : defaultSize,
    filters: filters as F,
  };
}

function writeState<F extends TableFilters>(key: string, state: TableState<F>, defaultSize: number): void {
  if (typeof window === "undefined") return;
  const params = new URLSearchParams(window.location.search);
  const prefix = `${key}.`;
  for (const [name, value] of Object.entries(state.filters)) {
    if (value) params.set(`${prefix}${name}`, value);
    else params.delete(`${prefix}${name}`);
  }
  if (state.page > 1) params.set(`${prefix}page`, String(state.page));
  else params.delete(`${prefix}page`);
  if (state.size !== defaultSize) params.set(`${prefix}size`, String(state.size));
  else params.delete(`${prefix}size`);
  const search = params.toString();
  const next = `${window.location.pathname}${search ? `?${search}` : ""}${window.location.hash}`;
  window.history.replaceState(window.history.state as unknown, "", next);
}

/**
 * Server-side table state (page / size / filters) kept in sync with the URL.
 * Each table namespaces its params with `key` so several tables can coexist on one page.
 */
export function useTableQuery<F extends TableFilters>(
  key: string,
  initialFilters: F,
  defaultSize = 20,
): TableQueryResult<F> {
  const [state, setState] = useState<TableState<F>>(() => readState(key, initialFilters, defaultSize));

  useEffect(() => {
    writeState(key, state, defaultSize);
  }, [key, state, defaultSize]);

  const setPage = useCallback((page: number, size?: number) => {
    setState((prev) => ({ ...prev, page, size: size && size > 0 ? size : prev.size }));
  }, []);

  const setFilters = useCallback((patch: Partial<F>) => {
    setState((prev) => ({ ...prev, page: 1, filters: { ...prev.filters, ...patch } }));
  }, []);

  const reset = useCallback(() => {
    setState({ page: 1, size: defaultSize, filters: { ...initialFilters } });
    // initialFilters 为模块级常量，这里只在 defaultSize 变化时重建回调。
  }, [defaultSize]);

  return { page: state.page, size: state.size, filters: state.filters, setPage, setFilters, reset };
}
