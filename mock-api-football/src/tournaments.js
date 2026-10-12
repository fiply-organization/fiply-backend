import { rngFor } from './rng.js';
import { lruGet, lruSet } from './lru.js';
import { config } from './config.js';
import { firstWindowFrom, kickoffMs, roundRobinRounds } from './schedule.js';
import { match } from './simulation.js';

export const SHOOTOUT_COMMENT = 'Penalty Shootout';

const MATCH_SPACING_WINDOWS = 6;
const LONGEST_MATCH_MINUTES = 160;

const FORMATS = {
  cup: [
    { label: 'Round of 16', month: 2, day: 17, count: 8, draw: true },
    { label: 'Quarter-finals', month: 5, day: 9, count: 4 },
    { label: 'Semi-finals', month: 9, day: 13, count: 2 },
    { label: 'Final', month: 11, day: 15, count: 1 }
  ],
  leaguePhase: [
    { label: 'League Stage - 1', month: 1, day: 3, count: 8, table: 0 },
    { label: 'League Stage - 2', month: 2, day: 3, count: 8, table: 1 },
    { label: 'League Stage - 3', month: 3, day: 7, count: 8, table: 2 },
    { label: 'League Stage - 4', month: 4, day: 5, count: 8, table: 3 },
    { label: 'Knockout Round Play-offs', month: 6, day: 7, count: 4, seeded: [[5, 12], [6, 11], [7, 10], [8, 9]] },
    { label: 'Quarter-finals', month: 8, day: 8, count: 4, seededAgainstWinners: [1, 2, 3, 4] },
    { label: 'Semi-finals', month: 10, day: 10, count: 2 },
    { label: 'Final', month: 11, day: 12, count: 1 }
  ]
};

const editions = new Map();
const EDITION_LIMIT = 16;

export function isTournament(league) {
  return league.kind !== 'league';
}

export function hasLeaguePhase(league) {
  return league.kind === 'leaguePhase';
}

export function roundLabelsOf(league) {
  return FORMATS[league.kind].map(round => round.label);
}

function matchDurationMs() {
  return Math.ceil(LONGEST_MATCH_MINUTES * config.matchScale * 60000);
}

function shuffled(items, rng) {
  const result = [...items];
  for (let i = result.length - 1; i > 0; i--) {
    const j = Math.floor(rng() * (i + 1));
    [result[i], result[j]] = [result[j], result[i]];
  }
  return result;
}

function buildEdition(league, year) {
  const rounds = FORMATS[league.kind];
  const drawn = shuffled(league.teams, rngFor('draw', league.id, year));
  const tableRounds = hasLeaguePhase(league) ? roundRobinRounds(drawn) : [];
  const slots = [];
  const byWindow = new Map();
  let previousRound = [];
  rounds.forEach((round, roundIndex) => {
    const base = firstWindowFrom(league, Date.UTC(year, round.month, round.day));
    const current = [];
    for (let index = 0; index < round.count; index++) {
      const slot = {
        league,
        year,
        w: base + index * MATCH_SPACING_WINDOWS,
        round: round.label,
        roundIndex,
        index,
        knockout: round.table === undefined,
        feeders: [],
        waitsFor: round.table === undefined && !round.draw ? previousRound : []
      };
      if (round.table !== undefined) {
        const [home, away] = tableRounds[round.table][index];
        slot.pair = () => ({ home, away });
      } else if (round.draw) {
        slot.pair = () => ({ home: drawn[index * 2], away: drawn[index * 2 + 1] });
      } else if (round.seeded) {
        const [homeSeed, awaySeed] = round.seeded[index];
        slot.dependsOnTable = true;
        slot.pair = () => {
          const ranking = leaguePhaseRanking(league, year);
          return { home: ranking[homeSeed - 1], away: ranking[awaySeed - 1] };
        };
      } else if (round.seededAgainstWinners) {
        const feeder = previousRound[previousRound.length - 1 - index];
        slot.feeders = [feeder];
        slot.pair = () => {
          const ranking = leaguePhaseRanking(league, year);
          return { home: ranking[round.seededAgainstWinners[index] - 1], away: winnerOf(feeder) };
        };
      } else {
        const first = previousRound[index * 2];
        const second = previousRound[index * 2 + 1];
        slot.feeders = [first, second];
        slot.pair = () => ({ home: winnerOf(first), away: winnerOf(second) });
      }
      current.push(slot);
      slots.push(slot);
      byWindow.set(slot.w, slot);
    }
    previousRound = current;
  });
  const tableSlots = slots.filter(slot => !slot.knockout);
  for (const slot of slots) {
    if (slot.dependsOnTable) {
      slot.feeders = tableSlots;
      slot.waitsFor = tableSlots;
    }
  }
  return { slots, byWindow, tableSlots };
}

function editionOf(league, year) {
  const key = `${league.id}:${year}`;
  const known = lruGet(editions, key);
  return known ?? lruSet(editions, key, buildEdition(league, year), EDITION_LIMIT);
}

function yearOfWindow(league, w) {
  return new Date(kickoffMs(league, w)).getUTCFullYear();
}

export function slotAt(league, w) {
  return editionOf(league, yearOfWindow(league, w)).byWindow.get(w) ?? null;
}

export function pairingAt(league, w) {
  const slot = slotAt(league, w);
  if (!slot) {
    return null;
  }
  const { home, away } = slot.pair();
  return { home, away, round: slot.round, knockout: slot.knockout };
}

function finishedAtMs(slot) {
  return kickoffMs(slot.league, slot.w) + matchDurationMs();
}

export function publishedAtMs(slot) {
  if (slot.waitsFor.length === 0) {
    return Date.UTC(slot.year, 0, 1);
  }
  return Math.max(...slot.waitsFor.map(finishedAtMs));
}

export function isPublished(slot, nowMs) {
  return nowMs >= publishedAtMs(slot);
}

export function editionSlots(league, year) {
  return editionOf(league, year).slots;
}

export function tableSlots(league, year) {
  return editionOf(league, year).tableSlots;
}

function winnerOf(slot) {
  return match(slot.league, slot.w).winner;
}

function leaguePhaseRanking(league, year) {
  const rows = new Map(league.teams.map(team => [team.id, { team, points: 0, goalsFor: 0, goalsAgainst: 0 }]));
  for (const slot of tableSlots(league, year)) {
    const m = match(league, slot.w);
    const home = rows.get(m.home.id);
    const away = rows.get(m.away.id);
    home.goalsFor += m.goalsHome;
    home.goalsAgainst += m.goalsAway;
    away.goalsFor += m.goalsAway;
    away.goalsAgainst += m.goalsHome;
    if (m.goalsHome > m.goalsAway) {
      home.points += 3;
    } else if (m.goalsHome < m.goalsAway) {
      away.points += 3;
    } else {
      home.points += 1;
      away.points += 1;
    }
  }
  return [...rows.values()]
    .sort((a, b) => b.points - a.points
      || (b.goalsFor - b.goalsAgainst) - (a.goalsFor - a.goalsAgainst)
      || b.goalsFor - a.goalsFor
      || a.team.name.localeCompare(b.team.name))
    .map(row => row.team);
}

export function leaguePhaseDescription(league, rank) {
  if (rank <= 4) {
    return `Promotion - ${league.name} (Knockout Stage)`;
  }
  if (rank <= 12) {
    return `Promotion - ${league.name} (Play-offs)`;
  }
  return null;
}

export function knockoutStatus(m, minutes) {
  const scale = config.matchScale;
  const elapsedFrom = (start, firstMinute, lastMinute) =>
    Math.min(lastMinute, firstMinute + Math.floor((minutes - start * scale) / scale));
  if (!m.extratime) {
    return null;
  }
  if (minutes < 110 * scale) {
    return { short: 'BT', long: 'Break Time', elapsed: 90, phase: 'live' };
  }
  if (minutes < 125 * scale) {
    return { short: 'ET', long: 'Extra Time', elapsed: elapsedFrom(110, 91, 105), phase: 'live' };
  }
  if (minutes < 128 * scale) {
    return { short: 'BT', long: 'Break Time', elapsed: 105, phase: 'live' };
  }
  if (minutes < 143 * scale) {
    return { short: 'ET', long: 'Extra Time', elapsed: elapsedFrom(128, 106, 120), phase: 'live' };
  }
  if (!m.penalty) {
    return { short: 'AET', long: 'Match Finished After Extra Time', elapsed: 120, phase: 'post' };
  }
  if (minutes < 148 * scale) {
    return { short: 'BT', long: 'Break Time', elapsed: 120, phase: 'live' };
  }
  if (minutes < 158 * scale) {
    return {
      short: 'P',
      long: 'Penalty In Progress',
      elapsed: 120,
      phase: 'live',
      shootoutProgress: (minutes - 148 * scale) / (10 * scale)
    };
  }
  return { short: 'PEN', long: 'Match Finished After Penalty', elapsed: 120, phase: 'post' };
}
