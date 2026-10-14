import http from "k6/http";
import { check, sleep } from "k6";
import exec from "k6/execution";
import { Counter, Trend } from "k6/metrics";

const BASE = __ENV.BASE_URL || "http://localhost:8080";
const MAILPIT = __ENV.MAILPIT_URL || "http://localhost:8025";
const PEAK_RATE = Number(__ENV.PEAK_RATE || 40);

const codeWait = new Trend("code_delivery_ms", true);
const signIns = new Counter("sign_ins_completed");
const limited = new Counter("rate_limited_429");
const serverErrors = new Counter("server_errors_5xx");

export const options = {
  scenarios: {
    wave: {
      executor: "ramping-arrival-rate",
      exec: "wave",
      startRate: 2,
      timeUnit: "1s",
      preAllocatedVUs: 200,
      maxVUs: 1500,
      stages: [
        { duration: "1m", target: Math.round(PEAK_RATE / 4) },
        { duration: "1m", target: Math.round(PEAK_RATE / 2) },
        { duration: "1m", target: PEAK_RATE },
        { duration: "2m", target: PEAK_RATE },
        { duration: "30s", target: 0 },
      ],
    },
    attacker: {
      executor: "constant-vus",
      exec: "attacker",
      vus: 5,
      duration: "5m",
      startTime: "30s",
    },
  },
  summaryTrendStats: ["avg", "p(50)", "p(95)", "p(99)", "max"],
};

function clientIp() {
  const n = exec.scenario.iterationInTest;
  return `198.18.${Math.floor(n / 250) % 250}.${(n % 250) + 1}`;
}

function post(path, body, name, ip, token) {
  const headers = { "Content-Type": "application/json", "X-Forwarded-For": ip, "Accept-Language": "pl" };
  if (token) headers.Authorization = `Bearer ${token}`;
  const response = http.post(`${BASE}${path}`, JSON.stringify(body), { headers, tags: { name } });
  if (response.status === 429) limited.add(1, { name });
  if (response.status >= 500 || response.status === 0) serverErrors.add(1, { name });
  return response;
}

function codeFor(email) {
  const started = Date.now();
  while (Date.now() - started < 15000) {
    const response = http.get(`${MAILPIT}/api/v1/search?query=${encodeURIComponent(`to:"${email}"`)}&limit=1`,
      { tags: { name: "mailpit" } });
    if (response.status === 200) {
      const messages = response.json("messages") || [];
      if (messages.length) {
        const match = /(\d{6})/.exec(messages[0].Subject || "");
        if (match) {
          codeWait.add(Date.now() - started);
          return match[1];
        }
      }
    }
    sleep(0.3);
  }
  return null;
}

export function wave() {
  const ip = clientIp();
  const email = `wave-${exec.scenario.iterationInTest}-${Date.now()}@example.com`;
  const start = post("/api/auth/email/start", { email }, "POST /api/auth/email/start", ip);
  if (!check(start, { "start 2xx": (r) => r.status >= 200 && r.status < 300 })) return;
  const code = codeFor(email);
  if (!check(code, { "code delivered": (c) => c !== null })) return;
  const verify = post("/api/auth/email/verify", { email, code }, "POST /api/auth/email/verify", ip);
  if (!check(verify, { "verify 200": (r) => r.status === 200 })) return;
  let tokens = verify.json();
  const account = http.get(`${BASE}/api/me/account`,
    { headers: { Authorization: `Bearer ${tokens.accessToken}`, "X-Forwarded-For": ip }, tags: { name: "GET /api/me/account" } });
  check(account, { "account 200": (r) => r.status === 200 });
  signIns.add(1);
  for (let i = 0; i < 2; i++) {
    sleep(2 + Math.random() * 3);
    const refresh = post("/api/auth/refresh", { refreshToken: tokens.refreshToken }, "POST /api/auth/refresh", ip);
    if (!check(refresh, { "refresh 200": (r) => r.status === 200 })) return;
    tokens = refresh.json();
  }
}

export function attacker() {
  const email = `attacker-${Math.floor(Math.random() * 1e9)}@example.com`;
  const response = post("/api/auth/email/start", { email }, "attacker POST /api/auth/email/start", "203.0.113.7");
  check(response, {
    "attacker gets 2xx or 429": (r) => r.status === 429 || (r.status >= 200 && r.status < 300),
    "429 carries Retry-After": (r) => r.status !== 429 || Number(r.headers["Retry-After"]) > 0,
  });
  sleep(0.2);
}
