import { useEffect, useState } from "react";
import { useQuery, useQueryClient } from "@tanstack/react-query";
import { Link, useParams } from "react-router-dom";
import {
  useAccount,
  useChainId,
  usePublicClient,
  useReadContract,
  useSwitchChain,
  useWriteContract,
} from "wagmi";
import { ApiError, ERC20_ABI, PAYMENT_ROUTER_ABI, countdown, formatUsdt, shortenAddress } from "@tidemall/shared";
import { useSessionToken } from "../lib/session";
import { createPaymentIntent, getPaymentIntent, type PaymentIntentView } from "../lib/payment";

const TERMINAL_STATUSES = new Set(["CONFIRMED", "EXPIRED", "REORGED", "UNDERPAID", "LATE_PAYMENT"]);

const STATUS_LABELS: Record<string, { label: string; hint: string; tone: string }> = {
  INITIATED: { label: "待支付", hint: "请在倒计时结束前完成链上转账", tone: "text-price" },
  TX_SEEN: { label: "交易已上链", hint: "等待区块确认，请不要关闭页面", tone: "text-brand" },
  CONFIRMING: { label: "确认中", hint: "等待区块确认，请不要关闭页面", tone: "text-brand" },
  CONFIRMED: { label: "支付成功", hint: "款项已进入托管，等待商家发货", tone: "text-brand" },
  EXPIRED: { label: "支付超时", hint: "订单支付窗口已关闭", tone: "text-[var(--text-3)]" },
  REORGED: { label: "链上回滚", hint: "交易所在区块被回滚，请重新支付", tone: "text-price" },
  UNDERPAID: { label: "金额不足", hint: "链上到账金额小于应付金额，请联系客服", tone: "text-price" },
  LATE_PAYMENT: { label: "超时支付", hint: "支付晚于订单截止时间，需人工处理", tone: "text-price" },
};

export default function Pay() {
  const { orderNo = "" } = useParams<{ orderNo: string }>();
  const token = useSessionToken();
  const queryClient = useQueryClient();
  const { address, isConnected } = useAccount();
  const chainId = useChainId();
  const publicClient = usePublicClient();
  const { switchChainAsync } = useSwitchChain();
  const { writeContractAsync } = useWriteContract();
  const [busy, setBusy] = useState(false);
  const [step, setStep] = useState<"idle" | "approving" | "paying">("idle");
  const [error, setError] = useState<string | null>(null);
  const [submittedTx, setSubmittedTx] = useState<string | null>(null);

  const intentQuery = useQuery({
    queryKey: ["payment", orderNo],
    queryFn: async () => {
      try {
        return await getPaymentIntent(orderNo);
      } catch (cause) {
        if (cause instanceof ApiError && cause.code === "PAYMENT_NOT_FOUND") {
          return createPaymentIntent(orderNo);
        }
        throw cause;
      }
    },
    enabled: Boolean(token && orderNo),
    refetchInterval: (query) => {
      const status = query.state.data?.status;
      return status && TERMINAL_STATUSES.has(status) ? false : 4000;
    },
  });

  const intent = intentQuery.data;
  const tokenAddress = intent?.tokenAddress;
  const routerAddress = intent?.routerAddress;
  const allowanceQuery = useReadContract({
    address: tokenAddress,
    abi: ERC20_ABI,
    functionName: "allowance",
    args: address && routerAddress ? [address, routerAddress] : undefined,
    query: { enabled: Boolean(address && tokenAddress && routerAddress) },
  });

  const confirmed = intent?.status === "CONFIRMED";
  useEffect(() => {
    if (confirmed) {
      void queryClient.invalidateQueries({ queryKey: ["orders"] });
    }
  }, [confirmed, queryClient]);

  async function pay(target: PaymentIntentView) {
    if (!address) return;
    if (!publicClient) {
      setError("未就绪的链上客户端，请稍后重试");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      if (chainId !== target.chainId) {
        await switchChainAsync({ chainId: target.chainId });
      }
      const amount = BigInt(target.chainAmount);
      const allowance = allowanceQuery.data ?? 0n;
      if (allowance < amount) {
        setStep("approving");
        const approveHash = await writeContractAsync({
          address: target.tokenAddress,
          abi: ERC20_ABI,
          functionName: "approve",
          args: [target.routerAddress, amount],
        });
        const approveReceipt = await publicClient.waitForTransactionReceipt({ hash: approveHash });
        if (approveReceipt.status !== "success") throw new Error("USDT 授权交易失败");
        await allowanceQuery.refetch();
      }
      setStep("paying");
      const deadline = BigInt(Math.floor(new Date(target.expiresAt).getTime() / 1000));
      const payHash = await writeContractAsync({
        address: target.routerAddress,
        abi: PAYMENT_ROUTER_ABI,
        functionName: "payOrder",
        args: [target.orderKey, target.merchantAddress, amount, deadline],
      });
      setSubmittedTx(payHash);
      const receipt = await publicClient.waitForTransactionReceipt({ hash: payHash });
      if (receipt.status !== "success") throw new Error("支付交易失败");
      await intentQuery.refetch();
    } catch (cause) {
      setError(cause instanceof Error ? cause.message : "支付失败");
    } finally {
      setBusy(false);
      setStep("idle");
    }
  }

  if (!token) {
    return (
      <div className="px-4 pt-10 text-center">
        <p className="text-sm text-[var(--text-2)]">连接钱包登录后继续支付</p>
        <div className="mt-4 flex justify-center">
          <Link
            to="/login"
            state={{ from: `/pay/${orderNo}` }}
            className="rounded-full bg-brand-gradient px-5 py-2 text-sm font-semibold text-white"
          >
            去登录
          </Link>
        </div>
      </div>
    );
  }

  const status = intent ? (STATUS_LABELS[intent.status] ?? {
    label: intent.status,
    hint: "支付状态同步中",
    tone: "text-[var(--text-3)]",
  }) : null;

  return (
    <div className="px-3 pb-28 pt-4">
      <div className="mb-3 flex items-center justify-between">
        <Link to="/orders" className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">订单支付</h1>
        <span className="w-10" />
      </div>

      {intentQuery.isLoading ? (
        <p className="py-10 text-center text-sm text-[var(--text-3)]">加载支付信息…</p>
      ) : intentQuery.isError ? (
        <div className="py-10 text-center">
          <p className="text-sm text-[var(--text-3)]">支付信息加载失败</p>
          <button
            type="button"
            onClick={() => void intentQuery.refetch()}
            className="mt-3 rounded-full border border-brand px-4 py-1.5 text-xs text-brand"
          >
            重新加载
          </button>
        </div>
      ) : intent && status ? (
        <div className="space-y-3">
          <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
            <header className="flex items-center justify-between text-xs">
              <span className="text-[var(--text-3)]">{intent.orderNo}</span>
              <span className={status.tone}>{status.label}</span>
            </header>
            <p className="mt-3 text-2xl font-bold text-price">{formatUsdt(intent.amountMinor)}</p>
            <p className="mt-1 text-[11px] text-[var(--text-3)]">{status.hint}</p>
            {intent.status === "INITIATED" ? (
              <p className="mt-2 text-[11px] text-[var(--text-3)]">
                剩余 {countdown(intent.expiresAt)} 自动关闭
              </p>
            ) : null}
            {intent.status === "TX_SEEN" || intent.status === "CONFIRMING" ? (
              <p className="mt-2 text-[11px] text-[var(--text-3)]">
                确认进度 {intent.confirmations}/{intent.requiredConfirmations}
              </p>
            ) : null}
          </section>

          {intent.status === "CONFIRMED" ? (
            <section className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
              <p className="text-3xl">✅</p>
              <p className="mt-2 text-sm font-semibold">USDT 已进入托管</p>
              <p className="mt-1 text-[11px] text-[var(--text-3)]">
                交易 {shortenAddress(intent.txHash ?? submittedTx)}
              </p>
              <Link
                to="/orders"
                className="mt-4 inline-block rounded-full bg-brand px-5 py-2 text-sm text-white"
              >
                查看订单
              </Link>
            </section>
          ) : null}

          {intent.status === "INITIATED" ? (
            <section className="rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
              <p className="text-xs text-[var(--text-3)]">支付方式</p>
              <div className="mt-2 flex items-center justify-between">
                <div>
                  <p className="text-sm font-medium">USDT（BEP-20）</p>
                  <p className="mt-0.5 text-[11px] text-[var(--text-3)]">
                    收款合约 {shortenAddress(intent.routerAddress)}
                  </p>
                </div>
                <span className="rounded-full bg-brand/10 px-2 py-1 text-[10px] text-brand">
                  {intent.chainId === 56 ? "BSC" : "BSC Testnet"}
                </span>
              </div>

              {!isConnected || !address ? (
                <div className="mt-4 flex justify-center">
                  <Link
            to="/login"
            state={{ from: `/pay/${orderNo}` }}
            className="rounded-full bg-brand-gradient px-5 py-2 text-sm font-semibold text-white"
          >
            去登录
          </Link>
                </div>
              ) : (
                <button
                  type="button"
                  disabled={busy}
                  onClick={() => void pay(intent)}
                  className="mt-4 w-full rounded-full bg-brand py-2.5 text-sm font-medium text-white disabled:opacity-60"
                >
                  {busy
                    ? step === "approving"
                      ? "授权 USDT…"
                      : "等待钱包确认…"
                    : (allowanceQuery.data ?? 0n) < BigInt(intent.chainAmount)
                      ? "授权并支付"
                      : "确认支付"}
                </button>
              )}

              {submittedTx ? (
                <p className="mt-9 text-center text-[11px] text-[var(--text-3)]">
                  已提交 {shortenAddress(submittedTx)}，等待链上确认…
                </p>
              ) : null}
              {error ? <p className="mt-2 text-center text-[11px] text-red-500">{error}</p> : null}
            </section>
          ) : null}

          {intent.status !== "INITIATED" && intent.status !== "CONFIRMED" ? (
            <section className="rounded-2xl bg-white p-5 text-center shadow-[var(--shadow-card)]">
              <p className="text-sm text-[var(--text-2)]">该支付意图已结束，请返回订单查看最新状态</p>
              <Link
                to="/orders"
                className="mt-4 inline-block rounded-full border border-brand px-5 py-2 text-sm text-brand"
              >
                返回订单
              </Link>
            </section>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}
