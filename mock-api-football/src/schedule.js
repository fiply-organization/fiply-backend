import { CANCELLED, CORRECTION_DELAY_MINUTES, GOAL_TAKEN_BACK, NO_SCORE, chaosOf } from './chaos.js';
import { config } from './config.js';
import { world } from './world.js';

const windowMs = config.cycleMinutes * 60000;
const scale = config.matchScale;

function leagueOffsetMs(league) {
  return league.ordinal === 2 ? Math.floor(windowMs / 2) : 0;
}

export function kickoffMs(league, w) {
  return w * windowMs + leagueOffsetMs(league);
}

export function windowAt(league, timeMs) {
  return Math.floor((timeMs - leagueOffsetMs(league)) / windowMs);
}

function roundRobinRounds(teams) {
  const n = teams.length;
  const rotating = teams.slice(1);
  const rounds = [];
  for (let r = 0; r < n - 1; r++) {
    const arrangement = [teams[0], ...rotating];
    const round = [];
    for (let i = 0; i < n / 2; i++) {
      const a = arrangement[i];
      const b = arrangement[n - 1 - i];
      round.push(r % 2 === 0 ? [a, b] : [b, a]);
    }
    rounds.push(round);
    rotating.push(rotating.shift());
  }
  return rounds;
}

function matchList(league) {
  if (!league.matchList) {
    const firstLeg = roundRobinRounds(league.teams);
    const allRounds = [...firstLeg, ...firstLeg.map(round => round.map(([home, away]) => [away, home]))];
    league.matchList = allRounds.flatMap((round, roundIdx) =>
      round.map(([home, away]) => ({ home, away, round: roundIdx + 1 }))
    );
  }
  return league.matchList;
}

export const ROUNDS_PER_SEASON = 18;

export function matchFor(league, w) {
  const list = matchList(league);
  const idx = ((w % list.length) + list.length) % list.length;
  return list[idx];
}

export function fixtureIdOf(league, w) {
  return w * 10 + league.ordinal;
}

export function parseFixtureId(id, nowMs) {
  if (!Number.isInteger(id) || id <= 0) {
    return null;
  }
  const ordinal = id % 10;
  const league = world.leagueByOrdinal(ordinal);
  if (!league) {
    return null;
  }
  const w = (id - ordinal) / 10;
  const { first, last } = allowedWindowRange(league, nowMs);
  if (w < first || w > last) {
    return null;
  }
  return { league, w };
}

export function seasonOf(league, w) {
  return new Date(kickoffMs(league, w)).getUTCFullYear();
}

export function seasonYears(nowMs) {
  const year = new Date(nowMs).getUTCFullYear();
  return [year - 1, year];
}

export function seasonWindowRange(league, year) {
  const startMs = Date.UTC(year, 0, 1);
  const endMs = Date.UTC(year + 1, 0, 1) - 1;
  const first = Math.ceil((startMs - leagueOffsetMs(league)) / windowMs);
  const last = Math.floor((endMs - leagueOffsetMs(league)) / windowMs);
  return { first, last };
}

export function allowedWindowRange(league, nowMs) {
  const [previousYear, currentYear] = seasonYears(nowMs);
  return {
    first: seasonWindowRange(league, previousYear).first,
    last: seasonWindowRange(league, currentYear).last
  };
}

export function statusAt(league, w, nowMs) {
  const minutes = (nowMs - kickoffMs(league, w)) / 60000;
  if (minutes < 0) {
    return { short: 'NS', long: 'Not Started', elapsed: null, phase: 'pre' };
  }
  if (chaosOf(fixtureIdOf(league, w)) === CANCELLED) {
    return { short: 'CANC', long: 'Match Cancelled', elapsed: null, phase: 'post' };
  }
  if (minutes < 45 * scale) {
    return { short: '1H', long: 'First Half', elapsed: Math.min(45, Math.floor(minutes / scale) + 1), phase: 'live' };
  }
  if (minutes < 60 * scale) {
    return { short: 'HT', long: 'Halftime', elapsed: 45, phase: 'live' };
  }
  if (minutes < 105 * scale) {
    return {
      short: '2H',
      long: 'Second Half',
      elapsed: Math.min(90, 46 + Math.floor((minutes - 60 * scale) / scale)),
      phase: 'live'
    };
  }
  const twist = chaosOf(fixtureIdOf(league, w));
  if (twist === NO_SCORE) {
    return { short: 'AWD', long: 'Technical Loss', elapsed: 90, phase: 'post' };
  }
  const takenBack = twist === GOAL_TAKEN_BACK
    && minutes >= 105 * scale + CORRECTION_DELAY_MINUTES * scale;
  return { short: 'FT', long: 'Match Finished', elapsed: 90, phase: 'post', goalTakenBack: takenBack };
}

export function lineupsPublishedAt(league, w, nowMs) {
  return nowMs >= kickoffMs(league, w) - Math.floor(60 * scale * 60000);
}

export function secondHalfStartMs(league, w) {
  return kickoffMs(league, w) + Math.floor(60 * scale * 60000);
}

export function liveWindows(nowMs) {
  const result = [];
  for (const league of world.leagues) {
    const w = windowAt(league, nowMs);
    const { first, last } = allowedWindowRange(league, nowMs);
    if (w < first || w > last) {
      continue;
    }
    const status = statusAt(league, w, nowMs);
    if (status.phase === 'live') {
      result.push({ league, w });
    }
  }
  return result;
}

export function lastFinishedWindow(league, nowMs) {
  const current = windowAt(league, nowMs);
  const status = statusAt(league, current, nowMs);
  return status.phase === 'post' ? current : current - 1;
}

export function windowsInRange(league, fromMs, toMs, nowMs) {
  const { first, last } = allowedWindowRange(league, nowMs);
  const offset = leagueOffsetMs(league);
  const lo = Math.max(first, Math.ceil((fromMs - offset) / windowMs));
  const hi = Math.min(last, Math.floor((toMs - offset) / windowMs));
  const result = [];
  for (let w = lo; w <= hi; w++) {
    result.push(w);
  }
  return result;
}

export function roundLabel(round) {
  return `Regular Season - ${round}`;
}
