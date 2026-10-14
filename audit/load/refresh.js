import http from "k6/http";
import { check } from "k6";
import exec from "k6/execution";
import { Counter } from "k6/metrics";

const BASE = __ENV.BASE_URL || "http://localhost:8080";
const RUN = __ENV.RUN_ID || "1";
const PEAK_RATE = Number(__ENV.PEAK_RATE || 800);
const reuse = new Counter("refresh_reuse_detected");

export const options = {
  scenarios: {
    storm: {
      executor: "ramping-arrival-rate",
      startRate: 50,
      timeUnit: "1s",
      preAllocatedVUs: 500,
      maxVUs: 10000,
      stages: [
        { duration: "1m", target: Math.round(PEAK_RATE / 8) },
        { duration: "1m", target: Math.round(PEAK_RATE / 4) },
        { duration: "1m", target: Math.round(PEAK_RATE / 2) },
        { duration: "1m", target: PEAK_RATE },
        { duration: "1m", target: PEAK_RATE },
      ],
    },
  },
  summaryTrendStats: ["avg", "p(50)", "p(95)", "p(99)", "max"],
};

let current = null;

export default function () {
  const vu = exec.vu.idInTest;
  if (vu > 10000) return;
  if (current === null) current = `load-refresh-${vu}-${RUN}`;
  const response = http.post(`${BASE}/api/auth/refresh`, JSON.stringify({ refreshToken: current }), {
    headers: { "Content-Type": "application/json", "X-Forwarded-For": `198.19.${Math.floor(vu / 250)}.${(vu % 250) + 1}` },
    tags: { name: "POST /api/auth/refresh" },
  });
  if (check(response, { "refresh 200": (r) => r.status === 200 })) {
    current = response.json("refreshToken");
  } else if (response.status === 401) {
    reuse.add(1);
  }
}
