import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { useAccount } from "wagmi";
import { ApiError } from "@tidemall/shared";
import { APP_ROUTES } from "../components/appRoutes";
import {
  applyMerchant,
  getMerchantApplication,
  type MerchantApplication,
  type MerchantApplicationInput,
  type MerchantStatus,
  type MerchantType,
} from "../lib/merchant";
import { getStoredWallet, useSessionToken } from "../lib/session";

const STATUS_META: Record<MerchantStatus, { label: string; tone: string; hint: string }> = {
  PENDING: {
    label: "审核中",
    tone: "bg-amber-50 text-amber-700",
    hint: "平台通常会在 1 个工作日内完成审核，请耐心等待。",
  },
  ACTIVE: {
    label: "已通过",
    tone: "bg-emerald-50 text-emerald-700",
    hint: "你的商户账户已开通，可使用同一钱包登录商户后台。",
  },
  SUSPENDED: {
    label: "已暂停",
    tone: "bg-red-50 text-red-700",
    hint: "商户账户已被暂停，如有疑问请联系平台客服。",
  },
  REJECTED: {
    label: "未通过",
    tone: "bg-red-50 text-red-700",
    hint: "请根据审核意见修改资料后重新提交。",
  },
};

function merchantConsoleUrl(): string {
  const configured = import.meta.env.VITE_MERCHANT_CONSOLE_URL;
  if (configured) return configured;
  if (typeof window !== "undefined" && window.location.hostname === "localhost") {
    return "http://localhost:5175";
  }
  return "/merchant";
}

function StatusCard({
  application,
  onReapply,
}: {
  application: MerchantApplication;
  onReapply: () => void;
}) {
  const meta = STATUS_META[application.status];
  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">商户入驻</h1>
        <span className="w-10" />
      </header>

      <section className="rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]">
        <span className={`inline-flex rounded-full px-3 py-1 text-xs font-medium ${meta.tone}`}>
          {meta.label}
        </span>
        <h2 className="mt-3 text-lg font-semibold">{application.name}</h2>
        <p className="mt-1 text-xs text-[var(--text-3)]">{meta.hint}</p>

        <dl className="mt-4 space-y-2 text-xs">
          <div className="flex justify-between gap-4">
            <dt className="text-[var(--text-3)]">商户类型</dt>
            <dd>{application.type === "COMPANY" ? "企业" : "个人"}</dd>
          </div>
          <div className="flex justify-between gap-4">
            <dt className="text-[var(--text-3)]">店铺标识</dt>
            <dd className="font-mono">{application.slug}</dd>
          </div>
          <div className="flex justify-between gap-4">
            <dt className="text-[var(--text-3)]">结算地址</dt>
            <dd className="max-w-[70%] break-all text-right font-mono">{application.payoutAddress}</dd>
          </div>
          <div className="flex justify-between gap-4">
            <dt className="text-[var(--text-3)]">提交时间</dt>
            <dd>{new Date(application.createdAt).toLocaleString()}</dd>
          </div>
        </dl>

        {application.reviewNote ? (
          <div className="mt-4 rounded-xl bg-[var(--bg-page)] p-3 text-xs">
            <p className="font-medium text-[var(--text-2)]">审核意见</p>
            <p className="mt-1 text-[var(--text-3)]">{application.reviewNote}</p>
          </div>
        ) : null}

        {application.status === "ACTIVE" ? (
          <a
            href={merchantConsoleUrl()}
            className="mt-5 block rounded-full bg-brand py-3 text-center text-sm font-medium text-white"
          >
            进入商户后台
          </a>
        ) : null}
        {application.status === "REJECTED" ? (
          <button
            type="button"
            onClick={onReapply}
            className="mt-5 w-full rounded-full bg-brand py-3 text-sm font-medium text-white"
          >
            修改资料并重新提交
          </button>
        ) : null}
      </section>
    </div>
  );
}

export default function MerchantApply() {
  const token = useSessionToken();
  const { address } = useAccount();
  const queryClient = useQueryClient();
  const applicationQuery = useQuery({
    queryKey: ["merchant-application"],
    queryFn: getMerchantApplication,
    enabled: Boolean(token),
    retry: false,
  });
  const [editing, setEditing] = useState(false);
  const [form, setForm] = useState({
    name: "",
    slug: "",
    type: "INDIVIDUAL" as MerchantType,
    payoutAddress: "",
    contactName: "",
    contactPhone: "",
    licenseNo: "",
  });
  const [error, setError] = useState<string | null>(null);

  const application = applicationQuery.data;
  const wallet = address ?? getStoredWallet() ?? "";
  const showForm = !application || editing;

  useEffect(() => {
    if (!application) return;
    setForm({
      name: application.name,
      slug: application.slug,
      type: application.type,
      payoutAddress: application.payoutAddress,
      contactName: application.contactName ?? "",
      contactPhone: application.contactPhone ?? "",
      licenseNo: "",
    });
  }, [application]);

  const mutation = useMutation({
    mutationFn: (input: MerchantApplicationInput) => applyMerchant(input),
    onSuccess: (saved) => {
      queryClient.setQueryData(["merchant-application"], saved);
      setEditing(false);
      setError(null);
    },
    onError: (cause) => {
      setError(cause instanceof ApiError ? cause.message : cause instanceof Error ? cause.message : "提交失败");
    },
  });

  if (!token) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-2)]">登录后申请成为商户</p>
        <Link to={APP_ROUTES.me} className="mt-4 inline-block rounded-full bg-brand px-5 py-2 text-sm text-white">
          去登录
        </Link>
      </div>
    );
  }

  if (applicationQuery.isLoading) {
    return <p className="px-3 py-16 text-center text-sm text-[var(--text-3)]">加载中…</p>;
  }

  if (applicationQuery.isError) {
    return (
      <div className="px-3 py-16 text-center">
        <p className="text-sm text-[var(--text-2)]">入驻信息加载失败</p>
        <button
          type="button"
          onClick={() => void applicationQuery.refetch()}
          className="mt-3 rounded-full bg-brand px-5 py-2 text-sm text-white"
        >
          重试
        </button>
      </div>
    );
  }

  if (application && !showForm) {
    return <StatusCard application={application} onReapply={() => setEditing(true)} />;
  }

  function submit() {
    setError(null);
    const name = form.name.trim();
    const slug = form.slug.trim().toLowerCase();
    const payoutAddress = (form.payoutAddress || wallet).trim();
    if (!name || !slug || !payoutAddress) {
      setError("请填写商户名称、店铺标识和结算地址");
      return;
    }
    if (!/^[a-z0-9](?:[a-z0-9-]{1,62}[a-z0-9])$/.test(slug)) {
      setError("店铺标识需为 3-64 位小写字母、数字或连字符");
      return;
    }
    if (!/^0x[0-9a-fA-F]{40}$/.test(payoutAddress)) {
      setError("结算地址需为 0x 开头的 40 位钱包地址");
      return;
    }
    mutation.mutate({
      name,
      slug,
      type: form.type,
      payoutAddress,
      contactName: form.contactName.trim() || undefined,
      contactPhone: form.contactPhone.trim() || undefined,
      kyc: form.licenseNo.trim() ? { licenseNo: form.licenseNo.trim() } : {},
    });
  }

  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <button type="button" onClick={() => setEditing(false)} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </button>
        <h1 className="text-base font-semibold">{application ? "重新提交资料" : "申请成为商户"}</h1>
        <span className="w-10" />
      </header>

      <section className="space-y-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        {application?.status === "REJECTED" && application.reviewNote ? (
          <p className="rounded-xl bg-red-50 p-3 text-xs text-red-700">上次审核意见：{application.reviewNote}</p>
        ) : null}

        <label className="block text-xs text-[var(--text-2)]">
          商户名称
          <input
            value={form.name}
            onChange={(event) => setForm((value) => ({ ...value, name: event.target.value }))}
            maxLength={80}
            className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm"
            placeholder="例如：声谷数码"
          />
        </label>

        <label className="block text-xs text-[var(--text-2)]">
          店铺标识
          <input
            value={form.slug}
            onChange={(event) => setForm((value) => ({ ...value, slug: event.target.value }))}
            maxLength={64}
            className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm font-mono"
            placeholder="shenggu-digital"
          />
          <span className="mt-1 block text-[10px] text-[var(--text-3)]">用于店铺链接，只能包含小写字母、数字和连字符。</span>
        </label>

        <label className="block text-xs text-[var(--text-2)]">
          商户类型
          <select
            value={form.type}
            onChange={(event) => setForm((value) => ({ ...value, type: event.target.value as MerchantType }))}
            className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm"
          >
            <option value="INDIVIDUAL">个人</option>
            <option value="COMPANY">企业</option>
          </select>
        </label>

        <label className="block text-xs text-[var(--text-2)]">
          结算钱包地址
          <input
            value={form.payoutAddress || wallet}
            onChange={(event) => setForm((value) => ({ ...value, payoutAddress: event.target.value }))}
            className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm font-mono"
            placeholder="0x..."
          />
        </label>

        <div className="grid grid-cols-2 gap-3">
          <label className="block text-xs text-[var(--text-2)]">
            联系人
            <input
              value={form.contactName}
              onChange={(event) => setForm((value) => ({ ...value, contactName: event.target.value }))}
              maxLength={80}
              className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm"
            />
          </label>
          <label className="block text-xs text-[var(--text-2)]">
            联系电话
            <input
              value={form.contactPhone}
              onChange={(event) => setForm((value) => ({ ...value, contactPhone: event.target.value }))}
              maxLength={32}
              className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm"
            />
          </label>
        </div>

        <label className="block text-xs text-[var(--text-2)]">
          证件 / 营业执照编号（选填）
          <input
            value={form.licenseNo}
            onChange={(event) => setForm((value) => ({ ...value, licenseNo: event.target.value }))}
            maxLength={120}
            className="mt-1 w-full rounded-xl border border-[var(--bg-page)] px-3 py-2.5 text-sm"
          />
        </label>

        {error ? <p className="text-xs text-red-600">{error}</p> : null}

        <button
          type="button"
          onClick={submit}
          disabled={mutation.isPending}
          className="w-full rounded-full bg-brand py-3 text-sm font-medium text-white disabled:opacity-60"
        >
          {mutation.isPending ? "提交中…" : "提交入驻申请"}
        </button>
        <p className="text-center text-[10px] text-[var(--text-3)]">
          提交后平台将审核资料，审核通过即可使用同一钱包登录商户后台。
        </p>
      </section>
    </div>
  );
}
