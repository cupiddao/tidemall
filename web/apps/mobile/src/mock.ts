export interface MockProduct {
  id: string;
  title: string;
  priceMinor: number;
  originalPriceMinor: number;
  merchant: string;
  cover: string;
  tag?: string;
}

export const categories = ["数码", "美妆", "服饰", "家居", "食品", "母婴", "运动", "图书", "汽车", "更多"];

export const flashSale: MockProduct[] = [
  { id: "f1", title: "降噪蓝牙耳机 Air Pro", priceMinor: 39_900_000, originalPriceMinor: 59_900_000, merchant: "声谷数码", cover: "🎧", tag: "限时" },
  { id: "f2", title: "冷萃咖啡液 20 条装", priceMinor: 6_900_000, originalPriceMinor: 9_900_000, merchant: "拾光咖啡", cover: "☕️", tag: "直降" },
  { id: "f3", title: "轻薄防晒外套 UPF50+", priceMinor: 12_900_000, originalPriceMinor: 19_900_000, merchant: "海岸线", cover: "🧥", tag: "新品" },
];

export const products: MockProduct[] = [
  { id: "p1", title: "智能手表 S8 运动心率血氧监测", priceMinor: 89_900_000, originalPriceMinor: 129_900_000, merchant: "声谷数码", cover: "⌚️", tag: "热卖" },
  { id: "p2", title: "氨基酸洁面乳 120ml 温和不紧绷", priceMinor: 5_900_000, originalPriceMinor: 7_900_000, merchant: "清屿护肤", cover: "🧴" },
  { id: "p3", title: "原木风收纳边几 客厅小户型", priceMinor: 23_900_000, originalPriceMinor: 29_900_000, merchant: "木言家居", cover: "🪵", tag: "包邮" },
  { id: "p4", title: "轻量跑步鞋 缓震回弹 男女同款", priceMinor: 32_900_000, originalPriceMinor: 45_900_000, merchant: "野径运动", cover: "👟" },
  { id: "p5", title: "手冲咖啡套装 含滤杯与分享壶", priceMinor: 18_900_000, originalPriceMinor: 24_900_000, merchant: "拾光咖啡", cover: "☕️" },
  { id: "p6", title: "有机棉四件套 60 支长绒棉", priceMinor: 45_900_000, originalPriceMinor: 59_900_000, merchant: "木言家居", cover: "🛏️", tag: "新品" },
];

export function findProduct(id: string): MockProduct | undefined {
  return [...products, ...flashSale].find((item) => item.id === id);
}
