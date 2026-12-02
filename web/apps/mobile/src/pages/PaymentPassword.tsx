import { useId, useState } from "react";
import type { FormEvent } from "react";
import { Link } from "react-router-dom";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { ApiError } from "@tidemall/shared";
import { APP_ROUTES } from "../components/appRoutes";
import {
  changePaymentPassword,
  fetchPaymentPasswordStatus,
  isValidPaymentPassword,
  setPaymentPassword,
} from "../lib/payment-password";
import { useSessionToken } from "../lib/session";

const PASSWORD_QUERY_KEY = ["payment-password"] as const;

const inputClass =
  "mt-1 w-full rounded-xl border border-black/10 bg-[var(--bg-page)] px-3 py-2.5 font-num text-sm tracking-[0.35em] text-[var(--text-1)] outline-none placeholder:font-sans placeholder:text-[var(--text-3)] placeholder:tracking-normal focus:border-brand/60 disabled:opacity-60";

interface FieldErrors {
  oldPassword?: string;
  password?: string;
  confirmPassword?: string;
}

/** 后端错误（含 423 锁定）原样展示；锁定额外补齐 15 分钟提示。 */
function describeError(cause: unknown): string {
  if (cause instanceof ApiError) {
    if (cause.status === 423 || cause.code === "PAYMENT_PASSWORD_LOCKED") {
      return cause.message.includes("15 分钟") ? cause.message : `${cause.message || "支付密码已锁定"}，请 15 分钟后再试`;
    }
    return cause.message || "操作失败，请稍后重试";
  }
  if (cause instanceof TypeError) return "网络错误，请稍后重试";
  return cause instanceof Error && cause.message ? cause.message : "操作失败，请稍后重试";
}

function formatLockedUntil(value: string | null): string {
  if (!value) return "15 分钟后";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "15 分钟后" : date.toLocaleString();
}

function PasswordField({
  label,
  value,
  onChange,
  error,
  disabled,
  autoFocus,
}: {
  label: string;
  value: string;
  onChange: (value: string) => void;
  error?: string;
  disabled?: boolean;
  autoFocus?: boolean;
}) {
  const id = useId();
  return (
    <div>
      <label htmlFor={id} className="block text-xs text-[var(--text-2)]">
        {label}
      </label>
      <input
        id={id}
        type="password"
        inputMode="numeric"
        pattern="[0-9]{6}"
        maxLength={6}
        autoComplete="new-password"
        autoFocus={autoFocus}
        disabled={disabled}
        value={value}
        onChange={(event) => onChange(event.target.value.replace(/\D/g, "").slice(0, 6))}
        placeholder="6 位数字"
        aria-invalid={Boolean(error)}
        aria-describedby={error ? `${id}-error` : undefined}
        className={inputClass}
      />
      {error ? (
        <p id={`${id}-error`} role="alert" className="mt-1 text-[11px] text-red-500">
          {error}
        </p>
      ) : null}
    </div>
  );
}

function SetPasswordForm({
  onSuccess,
  onConflict,
}: {
  onSuccess: (message: string) => void;
  onConflict: (message: string) => void;
}) {
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [errors, setErrors] = useState<FieldErrors>({});

  const mutation = useMutation({
    mutationFn: (value: string) => setPaymentPassword(value),
    onSuccess: () => {
      setPassword("");
      setConfirmPassword("");
      setErrors({});
      onSuccess("支付密码设置成功");
    },
    onError: (cause) => {
      // 已设置过（例如在另一个入口设置过）：刷新状态切到「修改」表单。
      if (cause instanceof ApiError && cause.code === "PAYMENT_PASSWORD_ALREADY_SET") {
        onConflict(cause.message || "支付密码已设置，请使用修改功能");
      }
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (mutation.isPending) return;
    const nextErrors: FieldErrors = {};
    if (!isValidPaymentPassword(password)) nextErrors.password = "支付密码需为 6 位数字";
    if (!isValidPaymentPassword(confirmPassword)) nextErrors.confirmPassword = "请再次输入 6 位数字支付密码";
    else if (password !== confirmPassword) nextErrors.confirmPassword = "两次输入的支付密码不一致";
    setErrors(nextErrors);
    if (nextErrors.password || nextErrors.confirmPassword) return;
    mutation.mutate(password);
  }

  return (
    <form onSubmit={submit} className="space-y-3" noValidate>
      <PasswordField
        label="支付密码"
        value={password}
        autoFocus
        disabled={mutation.isPending}
        onChange={(value) => {
          setPassword(value);
          setErrors((prev) => ({ ...prev, password: undefined }));
          mutation.reset();
        }}
        error={errors.password}
      />
      <PasswordField
        label="确认支付密码"
        value={confirmPassword}
        disabled={mutation.isPending}
        onChange={(value) => {
          setConfirmPassword(value);
          setErrors((prev) => ({ ...prev, confirmPassword: undefined }));
          mutation.reset();
        }}
        error={errors.confirmPassword}
      />
      {mutation.isError ? (
        <p role="alert" className="text-xs text-red-500">
          {describeError(mutation.error)}
        </p>
      ) : null}
      <button
        type="submit"
        disabled={mutation.isPending}
        className="w-full rounded-full bg-brand-gradient py-3 text-sm font-medium text-white shadow-sm disabled:opacity-60"
      >
        {mutation.isPending ? "提交中…" : "设置支付密码"}
      </button>
    </form>
  );
}

function ChangePasswordForm({
  locked,
  onSuccess,
  onConflict,
}: {
  locked: boolean;
  onSuccess: (message: string) => void;
  onConflict: (message: string) => void;
}) {
  const [oldPassword, setOldPassword] = useState("");
  const [password, setPassword] = useState("");
  const [confirmPassword, setConfirmPassword] = useState("");
  const [errors, setErrors] = useState<FieldErrors>({});

  const mutation = useMutation({
    mutationFn: (input: { oldPassword: string; newPassword: string }) =>
      changePaymentPassword(input.oldPassword, input.newPassword),
    onSuccess: () => {
      setOldPassword("");
      setPassword("");
      setConfirmPassword("");
      setErrors({});
      onSuccess("支付密码修改成功");
    },
    onError: (cause) => {
      // 状态过期（服务端已没有密码）：刷新状态切回「设置」表单。
      if (cause instanceof ApiError && cause.code === "PAYMENT_PASSWORD_NOT_SET") {
        onConflict(cause.message || "请先设置支付密码");
      }
    },
  });

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (mutation.isPending || locked) return;
    const nextErrors: FieldErrors = {};
    if (!isValidPaymentPassword(oldPassword)) nextErrors.oldPassword = "请输入 6 位数字原支付密码";
    if (!isValidPaymentPassword(password)) nextErrors.password = "新支付密码需为 6 位数字";
    if (!isValidPaymentPassword(confirmPassword)) nextErrors.confirmPassword = "请再次输入 6 位数字新支付密码";
    else if (password !== confirmPassword) nextErrors.confirmPassword = "两次输入的新支付密码不一致";
    setErrors(nextErrors);
    if (nextErrors.oldPassword || nextErrors.password || nextErrors.confirmPassword) return;
    mutation.mutate({ oldPassword, newPassword: password });
  }

  return (
    <form onSubmit={submit} className="space-y-3" noValidate>
      <PasswordField
        label="原支付密码"
        value={oldPassword}
        autoFocus
        disabled={mutation.isPending || locked}
        onChange={(value) => {
          setOldPassword(value);
          setErrors((prev) => ({ ...prev, oldPassword: undefined }));
          mutation.reset();
        }}
        error={errors.oldPassword}
      />
      <PasswordField
        label="新支付密码"
        value={password}
        disabled={mutation.isPending || locked}
        onChange={(value) => {
          setPassword(value);
          setErrors((prev) => ({ ...prev, password: undefined }));
          mutation.reset();
        }}
        error={errors.password}
      />
      <PasswordField
        label="确认新支付密码"
        value={confirmPassword}
        disabled={mutation.isPending || locked}
        onChange={(value) => {
          setConfirmPassword(value);
          setErrors((prev) => ({ ...prev, confirmPassword: undefined }));
          mutation.reset();
        }}
        error={errors.confirmPassword}
      />
      {mutation.isError ? (
        <p role="alert" className="text-xs text-red-500">
          {describeError(mutation.error)}
        </p>
      ) : null}
      <button
        type="submit"
        disabled={mutation.isPending || locked}
        className="w-full rounded-full bg-brand-gradient py-3 text-sm font-medium text-white shadow-sm disabled:opacity-60"
      >
        {mutation.isPending ? "提交中…" : locked ? "支付密码已锁定" : "确认修改"}
      </button>
    </form>
  );
}

export default function PaymentPassword() {
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const [notice, setNotice] = useState<string | null>(null);

  const statusQuery = useQuery({
    queryKey: PASSWORD_QUERY_KEY,
    queryFn: fetchPaymentPasswordStatus,
    enabled: Boolean(token),
    retry: false,
  });

  const status = statusQuery.data;
  const isSet = status?.set === true;
  const locked = status?.locked === true;

  function refreshStatus() {
    void queryClient.invalidateQueries({ queryKey: PASSWORD_QUERY_KEY });
  }

  function handleResult(message: string) {
    setNotice(message);
    refreshStatus();
  }

  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">支付密码</h1>
        <span className="w-10" />
      </header>

      {notice ? (
        <p role="status" className="mb-3 rounded-xl bg-emerald-50 p-3 text-xs text-emerald-700">
          {notice}
        </p>
      ) : null}

      {!token ? (
        <section className="rounded-2xl bg-white p-5 shadow-[var(--shadow-card)]">
          <p className="text-sm text-[var(--text-2)]">登录后可设置或修改支付密码</p>
          <p className="mt-1 text-[11px] leading-5 text-[var(--text-3)]">
            支付密码用于积分兑换等站内消费的二次确认，独立于登录密码。
          </p>
          <Link
            to={APP_ROUTES.login}
            state={{ from: APP_ROUTES.paymentPassword }}
            className="mt-4 block rounded-full bg-brand-gradient py-3 text-center text-sm font-medium text-white shadow-sm"
          >
            去登录
          </Link>
        </section>
      ) : statusQuery.isLoading ? (
        <p className="py-12 text-center text-sm text-[var(--text-3)]">加载中…</p>
      ) : statusQuery.isError ? (
        <section className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
          <p className="text-sm text-[var(--text-2)]">{describeError(statusQuery.error)}</p>
          <button
            type="button"
            onClick={() => void statusQuery.refetch()}
            className="mt-4 rounded-full bg-brand px-5 py-2 text-sm text-white"
          >
            重试
          </button>
        </section>
      ) : (
        <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
          <div className="flex items-center justify-between gap-3">
            <h2 className="text-sm font-semibold">{isSet ? "修改支付密码" : "设置支付密码"}</h2>
            <span
              className={`inline-flex items-center gap-1 text-[11px] ${
                locked ? "text-price" : isSet ? "text-[var(--success)]" : "text-[var(--text-3)]"
              }`}
            >
              <span
                className={`h-1.5 w-1.5 rounded-full ${
                  locked ? "bg-price" : isSet ? "bg-[var(--success)]" : "bg-[var(--text-3)]"
                }`}
              />
              {locked ? "已锁定" : isSet ? "已设置" : "未设置"}
            </span>
          </div>

          <p className="mt-2 text-[11px] leading-5 text-[var(--text-3)]">
            支付密码为 6 位数字，用于积分兑换等站内消费的二次确认，独立于登录密码，请勿与登录密码相同。
          </p>

          {locked ? (
            <p role="alert" className="mt-3 rounded-xl bg-red-50 p-3 text-xs leading-5 text-red-600">
              支付密码错误次数过多，已临时锁定，请 15 分钟后再试（预计解锁：{formatLockedUntil(status?.lockedUntil ?? null)}）。
            </p>
          ) : null}

          <div className="mt-4">
            {isSet ? (
              <ChangePasswordForm locked={locked} onSuccess={handleResult} onConflict={handleResult} />
            ) : (
              <SetPasswordForm onSuccess={handleResult} onConflict={handleResult} />
            )}
          </div>
        </section>
      )}
    </div>
  );
}
