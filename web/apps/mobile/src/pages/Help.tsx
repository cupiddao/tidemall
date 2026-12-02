import { Link } from "react-router-dom";
import { APP_ROUTES } from "../components/appRoutes";

interface FaqItem {
  question: string;
  answer: string;
}

const SUPPORT_EMAIL: string = import.meta.env.VITE_SUPPORT_EMAIL ?? "support@tidemall.io";

const FAQS: readonly FaqItem[] = [
  {
    question: "支持哪些支付方式？",
    answer:
      "目前仅支持 BSC 链上的 USDT。下单后请在支付倒计时内完成 approve 与 pay 两步链上操作，平台不收取额外 Gas，Gas 由你的钱包扣除。",
  },
  {
    question: "已经付款，但订单状态没有变化？",
    answer:
      "链上回执需要等待区块确认，支付页会自动轮询服务端订单状态。请勿重复支付；若几分钟后仍未更新，可凭订单号联系客服核对。",
  },
  {
    question: "订单超时未支付会怎样？",
    answer:
      "超过支付截止时间未完成链上支付的订单会自动关闭，库存会释放，需要重新下单。倒计时以页面显示为准。",
  },
  {
    question: "如何申请退款或售后？",
    answer:
      "进入「我的订单」→ 订单详情 → 申请售后，填写原因并提交。审核通过后按原链退回 USDT，退款进度可在订单详情查看。",
  },
  {
    question: "钱包已连接但页面提示未登录？",
    answer:
      "连接钱包后还需要完成一次签名登录（不消耗 Gas）。如果取消了签名，可在「我的」页面点击「签名登录」重新发起，无需重新连接钱包。",
  },
  {
    question: "平台会索要私钥或助记词吗？",
    answer:
      "不会。任何情况下都不要向他人提供私钥、助记词或短信验证码，也不要向个人地址转账。平台只会在登录时请求一次签名。",
  },
];

export default function Help() {
  return (
    <div className="px-3 pb-10 pt-4">
      <header className="mb-3 flex items-center justify-between">
        <Link to={APP_ROUTES.me} className="text-sm text-[var(--text-2)]">
          ‹ 返回
        </Link>
        <h1 className="text-base font-semibold">帮助与客服</h1>
        <span className="w-10" />
      </header>

      <section className="rounded-2xl bg-white px-4 py-2 shadow-[var(--shadow-card)]">
        <h2 className="py-2 text-sm font-semibold">常见问题</h2>
        <div className="divide-y divide-black/5">
          {FAQS.map((faq) => (
            <details key={faq.question} className="group py-3">
              <summary className="flex cursor-pointer list-none items-center justify-between gap-3 text-sm text-[var(--text-1)] [&::-webkit-details-marker]:hidden">
                <span>{faq.question}</span>
                <span className="shrink-0 text-[var(--text-3)] transition-transform group-open:rotate-90">
                  ›
                </span>
              </summary>
              <p className="mt-2 text-xs leading-5 text-[var(--text-2)]">{faq.answer}</p>
            </details>
          ))}
        </div>
      </section>

      <section className="mt-3 rounded-2xl bg-white p-4 shadow-[var(--shadow-card)]">
        <h2 className="text-sm font-semibold">联系我们</h2>
        <p className="mt-2 text-xs leading-5 text-[var(--text-2)]">
          客服邮箱：
          <a className="text-brand underline" href={`mailto:${SUPPORT_EMAIL}`}>
            {SUPPORT_EMAIL}
          </a>
        </p>
        <p className="mt-1 text-xs leading-5 text-[var(--text-2)]">服务时间：工作日 10:00–19:00（UTC+8）</p>
        <p className="mt-2 rounded-xl bg-black/[0.03] p-3 text-[11px] leading-5 text-[var(--text-3)]">
          来信请附上订单号与钱包地址（可只提供前 6 位与后 4 位）。为了账户安全，请勿发送私钥、助记词或签名原文。
        </p>
      </section>

      <p className="mt-3 px-1 text-[11px] leading-5 text-[var(--text-3)]">
        链上交易一经确认不可撤销，下单前请核对商品、金额与收款地址。
      </p>
    </div>
  );
}
