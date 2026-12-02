import http from "k6/http";
import { check, sleep } from "k6";

export const options = {
  scenarios: {
    catalog_read: {
      executor: "ramping-arrival-rate",
      startRate: 50,
      timeUnit: "1s",
      preAllocatedVUs: 100,
      maxVUs: 600,
      stages: [
        { target: 300, duration: "30s" },
        { target: 1000, duration: "60s" },
        { target: 0, duration: "15s" },
      ],
    },
  },
  thresholds: {
    http_req_failed: ["rate<0.01"],
    http_req_duration: ["p(95)<300"],
  },
};

const BASE = __ENV.BASE_URL || "http://localhost:8081";

export default function () {
  const list = http.get(`${BASE}/api/app/v1/products?page=1&size=20`);
  check(list, { "products 200": (r) => r.status === 200 });
  const home = http.get(`${BASE}/api/app/v1/home`);
  check(home, { "home 200": (r) => r.status === 200 });
  sleep(0.01);
}
