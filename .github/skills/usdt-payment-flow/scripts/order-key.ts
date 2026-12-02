/**
 * 生成 orderKey = keccak256(toUtf8Bytes(`${orderNo}|${salt}`))，与服务端 Java 实现保持一致。
 * 用法: npx tsx order-key.ts TM202611030001 9f2c...
 */
import { keccak256, toUtf8Bytes } from "viem";

const [orderNo, salt] = process.argv.slice(2);
if (!orderNo || !salt) {
  console.error("usage: npx tsx order-key.ts <orderNo> <salt>");
  process.exit(1);
}
console.log(keccak256(toUtf8Bytes(`${orderNo}|${salt}`)));
