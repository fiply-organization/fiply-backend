import http from "k6/http";
import { check, sleep } from "k6";
import { SharedArray } from "k6/data";
import exec from "k6/execution";

const BASE = __ENV.BASE_URL || "http://localhost:8080";
const ZONE = "Europe/Warsaw";
const TOKENS = new SharedArray("tokens", () => JSON.parse(open("./.work/tokens.json")));
const STEP = Number(__ENV.STEP_VUS || 500);
const PEAK = Number(__ENV.PEAK_VUS || 2000);
const RAMP = __ENV.RAMP || "2m";
const HOLD = __ENV.HOLD || "3m";

function stages() {
  const out = [];
  for (let vus = STEP; vus <= PEAK; vus += STEP) {
    out.push({ duration: RAMP, target: vus }, { duration: HOLD, target: vus });
  }
  out.push({ duration: "30s", target: 0 });
  return out;
}

export const options = {
  scenarios: {
    saturday: { executor: "ramping-vus", startVUs: 0, stages: stages(), gracefulRampDown: "20s" },
  },
  summaryTrendStats: ["avg", "p(50)", "p(95)", "p(99)", "max"],
  discardResponseBodies: false,
};

function today() {
  return new Date().toISOString().slice(0, 10);
}

function get(path, name, user) {
  const response = http.get(`${BASE}${path}`, { headers: { Authorization: `Bearer ${user.token}` }, tags: { name } });
  check(response, { [`${name} 2xx`]: (r) => r.status >= 200 && r.status < 300 });
  return response;
}

function put(path, body, name, user) {
  const response = http.put(`${BASE}${path}`, JSON.stringify(body), {
    headers: { Authorization: `Bearer ${user.token}`, "Content-Type": "application/json" },
    tags: { name },
  });
  check(response, { [`${name} 2xx`]: (r) => r.status >= 200 && r.status < 300 });
  return response;
}

function json(response) {
  try {
    return response.json();
  } catch (e) {
    return null;
  }
}

export function setup() {
  const user = TOKENS[0];
  const counts = json(get(`/api/competitions/counts?date=${today()}&status=ALL&zone=${ZONE}`, "setup", user)) || [];
  const live = [];
  const all = [];
  for (const row of counts) {
    const fixtures = json(get(`/api/competitions/${row.leagueApiId}/fixtures?date=${today()}&status=ALL&zone=${ZONE}`, "setup", user)) || [];
    for (const fixture of fixtures) {
      all.push(fixture.fixtureId);
      if (fixture.status === "live") live.push(fixture.fixtureId);
    }
  }
  return { competitions: counts.map((row) => row.leagueApiId), live, all };
}

const state = {};

function pick(list) {
  return list[Math.floor(Math.random() * list.length)];
}

function appStart(user) {
  get("/api/me/account", "GET /api/me/account", user);
  get("/api/sports", "GET /api/sports", user);
  get("/api/sports/football/competitions", "GET /api/sports/{id}/competitions", user);
  const groups = json(get("/api/me/groups", "GET /api/me/groups", user)) || [];
  return { groups: groups.map((g) => g.id) };
}

function typy(user, data) {
  const day = today();
  get(`/api/competitions/counts?date=${day}&status=ALL&zone=${ZONE}`, "GET /api/competitions/counts", user);
  get(`/api/me/fixtures/days?month=${day.slice(0, 7)}&zone=${ZONE}`, "GET /api/me/fixtures/days", user);
  const open = [pick(data.competitions), pick(data.competitions)];
  for (const id of open) {
    get(`/api/competitions/${id}/fixtures?date=${day}&status=ALL&zone=${ZONE}`, "GET /api/competitions/{id}/fixtures", user);
  }
  const refreshes = 1 + Math.floor(Math.random() * 2);
  for (let i = 0; i < refreshes; i++) {
    sleep(30);
    get(`/api/competitions/counts?date=${day}&status=ALL&zone=${ZONE}`, "GET /api/competitions/counts", user);
    get(`/api/competitions/${open[0]}/fixtures?date=${day}&status=ALL&zone=${ZONE}`, "GET /api/competitions/{id}/fixtures", user);
  }
}

function seedUpcomingFixture(userNumber) {
  const league = (userNumber % 10) + 1;
  return 9900000 + league * 1000 + 190 + Math.floor(Math.random() * 10);
}

function seedFinishedFixture(userNumber) {
  const league = (userNumber % 10) + 1;
  return 9900000 + league * 1000 + 160 + Math.floor(Math.random() * 30);
}

function match(user, userNumber, data) {
  const roll = Math.random();
  const id = roll < 0.5 && data.live.length ? pick(data.live) : roll < 0.75 ? seedFinishedFixture(userNumber) : seedUpcomingFixture(userNumber);
  get(`/api/fixtures/${id}`, "GET /api/fixtures/{id}", user);
  get(`/api/fixtures/${id}/my-prediction`, "GET /api/fixtures/{id}/my-prediction", user);
  get(`/api/fixtures/${id}/predictions/distribution`, "GET /api/fixtures/{id}/predictions/distribution", user);
  get(`/api/fixtures/${id}/events`, "GET /api/fixtures/{id}/events", user);
  get(`/api/fixtures/${id}/stats`, "GET /api/fixtures/{id}/stats", user);
  sleep(3 + Math.random() * 5);
  get(`/api/fixtures/${id}/lineups`, "GET /api/fixtures/{id}/lineups", user);
  get(`/api/fixtures/${id}/form`, "GET /api/fixtures/{id}/form", user);
  if (id >= 9900000 && id % 1000 < 190) {
    get(`/api/fixtures/${id}/prediction/result`, "GET /api/fixtures/{id}/prediction/result", user);
  }
  if (Math.random() < 0.3) {
    const upcoming = seedUpcomingFixture(userNumber);
    sleep(2 + Math.random() * 4);
    put(`/api/fixtures/${upcoming}/prediction`,
      { homeGoals: Math.floor(Math.random() * 4), awayGoals: Math.floor(Math.random() * 3), cardsBucket: "ONE_TO_FOUR" },
      "PUT /api/fixtures/{id}/prediction", user);
    get(`/api/fixtures/${upcoming}/my-prediction`, "GET /api/fixtures/{id}/my-prediction", user);
  }
}

function rankings(user, groups) {
  const friends = Math.random() < 0.3;
  get(`/api/leaderboard/ladder?sport=football&scope=${friends ? "FRIENDS" : "GLOBAL"}&around=ME&limit=50`,
    "GET /api/leaderboard/ladder", user);
  get("/api/me/rank?sport=football", "GET /api/me/rank", user);
  if (groups.length && Math.random() < 0.5) {
    const group = pick(groups);
    sleep(2 + Math.random() * 3);
    get(`/api/groups/${group}`, "GET /api/groups/{id}", user);
    get(`/api/leaderboard?groupId=${group}&limit=100`, "GET /api/leaderboard?groupId", user);
  }
}

export default function (data) {
  const vu = exec.vu.idInTest;
  const userNumber = ((vu - 1) % TOKENS.length) + 1;
  const user = TOKENS[userNumber - 1];
  if (!state.started) {
    state.started = true;
    Object.assign(state, appStart(user));
    sleep(1 + Math.random() * 2);
  }
  const roll = Math.random();
  if (roll < 0.5) {
    typy(user, data);
  } else if (roll < 0.8) {
    match(user, userNumber, data);
  } else {
    rankings(user, state.groups || []);
  }
  sleep(3 + Math.random() * 7);
}
