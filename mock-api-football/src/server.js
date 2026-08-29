import http from 'node:http';
import { config } from './config.js';
import { routes } from './handlers.js';

let requestsToday = 0;
let requestsDay = '';
let requestsThisMinute = 0;
let requestsMinute = '';

function countRequest(nowMs) {
  const stamp = new Date(nowMs).toISOString();
  const day = stamp.slice(0, 10);
  if (day !== requestsDay) {
    requestsDay = day;
    requestsToday = 0;
  }
  const minute = stamp.slice(0, 16);
  if (minute !== requestsMinute) {
    requestsMinute = minute;
    requestsThisMinute = 0;
  }
  requestsToday++;
  requestsThisMinute++;
  return requestsToday;
}

function sendJson(res, statusCode, body, extraHeaders) {
  const payload = JSON.stringify(body);
  res.writeHead(statusCode, {
    'content-type': 'application/json; charset=utf-8',
    ...extraHeaders
  });
  res.end(payload);
}

function rateLimitHeaders() {
  return {
    'x-ratelimit-requests-limit': String(config.dailyLimit),
    'x-ratelimit-requests-remaining': String(Math.max(0, config.dailyLimit - requestsToday)),
    'X-RateLimit-Limit': String(config.minuteLimit),
    'X-RateLimit-Remaining': String(Math.max(0, config.minuteLimit - requestsThisMinute))
  };
}

function failureBody(get, params, errors) {
  return {
    get,
    parameters: Object.keys(params).length > 0 ? params : [],
    errors,
    results: 0,
    paging: { current: 1, total: 1 },
    response: []
  };
}

function handle(req, res) {
  const nowMs = Date.now();
  const url = new URL(req.url, 'http://localhost');
  const path = url.pathname.replace(/\/+$/, '') || '/';
  if (path === '/healthz') {
    res.writeHead(200, { 'content-type': 'text/plain' });
    res.end('ok');
    return;
  }
  if (req.method !== 'GET') {
    sendJson(res, 405, failureBody(path.slice(1), {}, { method: 'Only GET is supported.' }));
    return;
  }
  const billed = path !== '/status';
  if (billed) {
    countRequest(nowMs);
  }
  const headers = rateLimitHeaders();
  const apiKey = req.headers['x-apisports-key'];
  if (apiKey === 'force-429') {
    sendJson(res, 429, failureBody(path.slice(1), {}, { rateLimit: 'Too many requests.' }), headers);
    return;
  }
  if (billed && requestsThisMinute > config.minuteLimit) {
    sendJson(res, 429, failureBody(path.slice(1), {}, {
      rateLimit: 'Too many requests in one minute.'
    }), headers);
    return;
  }
  if (billed && requestsToday > config.dailyLimit) {
    sendJson(res, 429, failureBody(path.slice(1), {}, {
      rateLimit: 'You have exceeded the daily requests limit of your subscription.'
    }), headers);
    return;
  }
  if (config.requireApiKey && (!apiKey || apiKey.length === 0)) {
    sendJson(
      res,
      200,
      failureBody(path.slice(1) || 'status', {}, {
        token: 'Error/Missing application key. Go to https://www.api-football.com/documentation-v3 to learn how to get your API application key.'
      }),
      headers
    );
    return;
  }
  const handler = routes[path];
  if (!handler) {
    sendJson(res, 404, failureBody(path.slice(1), {}, { endpoint: 'This endpoint does not exist.' }), headers);
    return;
  }
  const params = {};
  for (const [name, value] of url.searchParams) {
    if (!(name in params)) {
      params[name] = value;
    }
  }
  const started = process.hrtime.bigint();
  const body = handler(params, nowMs, { requestsToday });
  const elapsedMs = Number(process.hrtime.bigint() - started) / 1e6;
  console.log(`${new Date(nowMs).toISOString()} GET ${path}${url.search} -> ${body.results} results (${elapsedMs.toFixed(1)} ms)`);
  sendJson(res, 200, body, headers);
}

const server = http.createServer((req, res) => {
  try {
    handle(req, res);
  } catch (error) {
    console.error(`request failed: ${req.method} ${req.url}`, error);
    if (!res.headersSent) {
      sendJson(res, 500, failureBody('internal', {}, { internal: 'Mock internal error.' }));
    } else {
      res.end();
    }
  }
});

server.listen(config.port, () => {
  console.log(
    `mock-api-football listening on :${config.port} (seed=${config.seed}, cycle=${config.cycleMinutes}m, requireKey=${config.requireApiKey})`
  );
});
