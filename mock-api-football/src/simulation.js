import { lruGet, lruSet } from './lru.js';
import { chance, pick, pickInt, poisson, rngFor, weightedPick } from './rng.js';
import { world } from './world.js';
import {
  fixtureIdOf,
  kickoffMs,
  lastFinishedWindow,
  matchFor,
  roundLabel,
  seasonOf,
  secondHalfStartMs,
  statusAt,
  allowedWindowRange
} from './schedule.js';
import { SHOOTOUT_COMMENT } from './tournaments.js';

const SCORER_WEIGHTS = { Attacker: 8, Midfielder: 3, Defender: 1, Goalkeeper: 0 };

const matchCachesBySeason = new Map();
const MATCH_CACHE_LIMIT = 20000;

function matchCacheFor(season) {
  const known = matchCachesBySeason.get(season);
  if (known !== undefined) {
    return known;
  }
  const cache = new Map();
  matchCachesBySeason.set(season, cache);
  const newest = Math.max(...matchCachesBySeason.keys());
  for (const year of [...matchCachesBySeason.keys()]) {
    if (year < newest - 1) {
      matchCachesBySeason.delete(year);
    }
  }
  return cache;
}

function clamp(value, min, max) {
  return Math.min(max, Math.max(min, value));
}

export function isoUtc(ms) {
  return new Date(ms).toISOString().replace(/\.\d{3}Z$/, '+00:00');
}

export function lambdas(home, away) {
  return {
    home: clamp(1.45 * home.strength / away.strength, 0.4, 3.2),
    away: clamp(1.1 * away.strength / home.strength, 0.3, 2.8)
  };
}

export function distinctPicks(rng, items, count) {
  const pool = [...items];
  const result = [];
  while (result.length < count && pool.length > 0) {
    const index = Math.floor(rng() * pool.length);
    result.push(pool.splice(index, 1)[0]);
  }
  return result;
}

function outfieldStarters(team) {
  return team.starters.filter(entry => entry.player.position !== 'Goalkeeper').map(entry => entry.player);
}

function goalEvents(rng, team, count, firstMinute = 1, lastMinute = 90) {
  const starters = team.starters.map(entry => entry.player);
  const events = [];
  for (let i = 0; i < count; i++) {
    const minute = pickInt(rng, firstMinute, lastMinute);
    const scorer = weightedPick(rng, starters, player => SCORER_WEIGHTS[player.position]);
    const penalty = chance(rng, 0.08);
    let assist = null;
    if (!penalty && chance(rng, 0.65)) {
      assist = pick(rng, starters.filter(player => player.id !== scorer.id));
    }
    events.push({
      minute,
      teamId: team.id,
      type: 'Goal',
      detail: penalty ? 'Penalty' : 'Normal Goal',
      playerId: scorer.id,
      assistId: assist ? assist.id : null
    });
  }
  return events;
}

function cardEvents(rng, team) {
  const candidates = outfieldStarters(team);
  const events = [];
  const yellows = pickInt(rng, 0, 3);
  for (let i = 0; i < yellows; i++) {
    events.push({
      minute: pickInt(rng, 12, 90),
      teamId: team.id,
      type: 'Card',
      detail: 'Yellow Card',
      playerId: pick(rng, candidates).id,
      assistId: null
    });
  }
  if (chance(rng, 0.05)) {
    events.push({
      minute: pickInt(rng, 50, 90),
      teamId: team.id,
      type: 'Card',
      detail: 'Red Card',
      playerId: pick(rng, candidates).id,
      assistId: null
    });
  }
  return events;
}

function substitutionEvents(rng, team) {
  const outs = distinctPicks(rng, outfieldStarters(team), 3);
  const ins = distinctPicks(rng, team.bench.slice(1), 3);
  const minutes = [pickInt(rng, 46, 88), pickInt(rng, 46, 88), pickInt(rng, 46, 88)].sort((a, b) => a - b);
  return minutes.map((minute, i) => ({
    minute,
    teamId: team.id,
    type: 'subst',
    detail: `Substitution ${i + 1}`,
    playerId: outs[i].id,
    assistId: ins[i].id
  }));
}

function shootout(rng, home, away) {
  const takers = team => outfieldStarters(team);
  const kicks = [];
  const scored = { [home.id]: 0, [away.id]: 0 };
  for (let round = 0; round < 5 || scored[home.id] === scored[away.id]; round++) {
    for (const team of [home, away]) {
      const taker = takers(team)[round % takers(team).length];
      const goal = chance(rng, 0.76);
      if (goal) {
        scored[team.id]++;
      }
      kicks.push({
        minute: 121,
        teamId: team.id,
        type: 'Goal',
        detail: goal ? 'Penalty' : 'Missed Penalty',
        playerId: taker.id,
        assistId: null,
        comments: SHOOTOUT_COMMENT,
        shootout: true
      });
    }
    if (round > 30) {
      break;
    }
  }
  return { kicks, score: { home: scored[home.id], away: scored[away.id] } };
}

function decide(rng, pairing, rates, events, goalsHome, goalsAway) {
  const fulltime = { home: goalsHome, away: goalsAway };
  if (!pairing.knockout || goalsHome !== goalsAway) {
    return { fulltime, extratime: null, penalty: null };
  }
  const extraHome = poisson(rng, rates.home * 0.3, 2);
  const extraAway = poisson(rng, rates.away * 0.3, 2);
  events.push(...goalEvents(rng, pairing.home, extraHome, 91, 120), ...goalEvents(rng, pairing.away, extraAway, 91, 120));
  const extratime = { home: extraHome, away: extraAway };
  if (extraHome !== extraAway) {
    return { fulltime, extratime, penalty: null };
  }
  const { kicks, score } = shootout(rng, pairing.home, pairing.away);
  events.push(...kicks);
  return { fulltime, extratime, penalty: score };
}

function winnerOf(home, away, goalsHome, goalsAway, penalty) {
  if (goalsHome !== goalsAway) {
    return goalsHome > goalsAway ? home : away;
  }
  if (penalty) {
    return penalty.home > penalty.away ? home : away;
  }
  return null;
}

export function match(league, w) {
  const id = fixtureIdOf(league, w);
  const cache = matchCacheFor(seasonOf(league, w));
  const cached = lruGet(cache, id);
  if (cached) {
    return cached;
  }
  const pairing = matchFor(league, w);
  const { home, away, round } = pairing;
  const rng = rngFor('match', id);
  const referee = pick(rng, world.referees);
  const rates = lambdas(home, away);
  const goalsHome = poisson(rng, rates.home, 5);
  const goalsAway = poisson(rng, rates.away, 5);
  const events = [
    ...goalEvents(rng, home, goalsHome),
    ...goalEvents(rng, away, goalsAway),
    ...cardEvents(rng, home),
    ...cardEvents(rng, away),
    ...substitutionEvents(rng, home),
    ...substitutionEvents(rng, away)
  ];
  const { fulltime, extratime, penalty } = decide(rng, pairing, rates, events, goalsHome, goalsAway);
  events.sort((a, b) => a.minute - b.minute);
  const totalHome = goalsHome + (extratime ? extratime.home : 0);
  const totalAway = goalsAway + (extratime ? extratime.away : 0);
  const htHome = events.filter(e => e.type === 'Goal' && e.teamId === home.id && e.minute <= 45).length;
  const htAway = events.filter(e => e.type === 'Goal' && e.teamId === away.id && e.minute <= 45).length;
  const result = {
    id,
    league,
    w,
    home,
    away,
    round,
    knockout: Boolean(pairing.knockout),
    goalsHome: totalHome,
    goalsAway: totalAway,
    fulltime,
    extratime,
    penalty,
    winner: winnerOf(home, away, totalHome, totalAway, penalty),
    htHome,
    htAway,
    events,
    referee
  };
  return lruSet(cache, id, result, MATCH_CACHE_LIMIT);
}

export function matchStatus(m, nowMs) {
  return statusAt(m.league, m.w, nowMs);
}

export function visibleEvents(m, status) {
  if (status.phase === 'pre' || status.short === 'CANC' || status.short === 'AWD') {
    return [];
  }
  if (status.phase === 'live') {
    const played = m.events.filter(event => !event.shootout && event.minute <= status.elapsed);
    if (status.shootoutProgress === undefined) {
      return played;
    }
    const kicks = m.events.filter(event => event.shootout);
    return [...played, ...kicks.slice(0, Math.floor(kicks.length * Math.min(1, status.shootoutProgress)))];
  }
  if (!status.goalTakenBack) {
    return m.events;
  }
  const lastGoal = m.events.map(event => event.type).lastIndexOf('Goal');
  return lastGoal < 0 ? m.events : m.events.filter((event, index) => index !== lastGoal);
}

export function scoreAt(m, status) {
  if (status.phase === 'pre' || status.short === 'CANC' || status.short === 'AWD') {
    return { home: null, away: null };
  }
  const visible = visibleEvents(m, status).filter(e => !e.shootout);
  return {
    home: visible.filter(e => e.type === 'Goal' && e.teamId === m.home.id).length,
    away: visible.filter(e => e.type === 'Goal' && e.teamId === m.away.id).length
  };
}

function teamRef(team) {
  return { id: team.id, name: team.name, logo: team.logo };
}

function playerRefById(id) {
  if (id === null) {
    return { id: null, name: null };
  }
  const player = world.playersById.get(id);
  return { id: player.id, name: player.name };
}

export function leagueRef(league, season, round) {
  return {
    id: league.id,
    name: league.name,
    country: league.country.name,
    logo: league.logo,
    flag: league.country.flag,
    season,
    round: round ?? null
  };
}

export function fixtureJson(m, nowMs) {
  const status = matchStatus(m, nowMs);
  const kickoff = kickoffMs(m.league, m.w);
  const score = scoreAt(m, status);
  const halftimeKnown = status.phase === 'post' || (status.phase === 'live' && status.elapsed >= 45);
  const secondHalfKnown = status.phase === 'post' || (status.phase === 'live' && status.elapsed >= 46);
  let winnerHome = null;
  let winnerAway = null;
  if (status.phase === 'post' && m.knockout && m.winner) {
    winnerHome = m.winner.id === m.home.id;
    winnerAway = !winnerHome;
  } else if (status.phase !== 'pre' && score.home !== score.away) {
    winnerHome = score.home > score.away;
    winnerAway = !winnerHome;
  }
  const decided = status.phase === 'post' && m.knockout;
  return {
    fixture: {
      id: m.id,
      referee: m.referee,
      timezone: 'UTC',
      date: isoUtc(kickoff),
      timestamp: Math.floor(kickoff / 1000),
      periods: {
        first: status.phase === 'pre' ? null : Math.floor(kickoff / 1000),
        second: secondHalfKnown ? Math.floor(secondHalfStartMs(m.league, m.w) / 1000) : null
      },
      venue: { id: m.home.venue.id, name: m.home.venue.name, city: m.home.venue.city },
      status: { long: status.long, short: status.short, elapsed: status.elapsed, extra: null }
    },
    league: leagueRef(m.league, seasonOf(m.league, m.w), roundLabel(m.round)),
    teams: {
      home: { ...teamRef(m.home), winner: winnerHome },
      away: { ...teamRef(m.away), winner: winnerAway }
    },
    goals: { home: score.home, away: score.away },
    score: {
      halftime: halftimeKnown ? { home: m.htHome, away: m.htAway } : { home: null, away: null },
      fulltime: status.phase !== 'post'
        ? { home: null, away: null }
        : decided ? m.fulltime : { home: score.home, away: score.away },
      extratime: decided && m.extratime ? m.extratime : { home: null, away: null },
      penalty: decided && m.penalty ? m.penalty : { home: null, away: null }
    }
  };
}

export function eventsJson(m, nowMs) {
  const status = matchStatus(m, nowMs);
  return visibleEvents(m, status).map(event => ({
    time: { elapsed: event.shootout ? 120 : event.minute, extra: null },
    team: teamRef(world.teamsById.get(event.teamId)),
    player: playerRefById(event.playerId),
    assist: playerRefById(event.assistId),
    type: event.type,
    detail: event.detail,
    comments: event.comments ?? null
  }));
}

export function rawStats(m, status) {
  const rng = rngFor('stats', m.id);
  const possessionHome = clamp(
    50 + Math.round((m.home.strength - m.away.strength) * 25) + pickInt(rng, -4, 4),
    34,
    66
  );
  const base = {
    shotsHome: m.goalsHome * 2 + pickInt(rng, 4, 12),
    shotsAway: m.goalsAway * 2 + pickInt(rng, 3, 10),
    shotsOnHome: m.goalsHome + pickInt(rng, 1, 5),
    shotsOnAway: m.goalsAway + pickInt(rng, 1, 4),
    foulsHome: pickInt(rng, 6, 16),
    foulsAway: pickInt(rng, 6, 16),
    cornersHome: pickInt(rng, 2, 10),
    cornersAway: pickInt(rng, 1, 9),
    offsidesHome: pickInt(rng, 0, 5),
    offsidesAway: pickInt(rng, 0, 5),
    passesHome: pickInt(rng, 350, 620),
    passesAway: pickInt(rng, 320, 600),
    accuracyHome: pickInt(rng, 72, 91),
    accuracyAway: pickInt(rng, 70, 90)
  };
  const progress = status.phase === 'pre' ? 0 : status.phase === 'post' ? 1 : status.elapsed / 90;
  const score = scoreAt(m, status);
  const visible = visibleEvents(m, status);
  const cardCount = (teamId, detail) =>
    visible.filter(e => e.type === 'Card' && e.teamId === teamId && e.detail === detail).length;
  const scale = value => Math.round(value * progress);
  const shotsOnHome = Math.max(score.home ?? 0, scale(base.shotsOnHome));
  const shotsOnAway = Math.max(score.away ?? 0, scale(base.shotsOnAway));
  return {
    possessionHome,
    possessionAway: 100 - possessionHome,
    shotsHome: Math.max(shotsOnHome, scale(base.shotsHome)),
    shotsAway: Math.max(shotsOnAway, scale(base.shotsAway)),
    shotsOnHome,
    shotsOnAway,
    foulsHome: scale(base.foulsHome),
    foulsAway: scale(base.foulsAway),
    cornersHome: scale(base.cornersHome),
    cornersAway: scale(base.cornersAway),
    offsidesHome: scale(base.offsidesHome),
    offsidesAway: scale(base.offsidesAway),
    passesHome: scale(base.passesHome),
    passesAway: scale(base.passesAway),
    accuracyHome: base.accuracyHome,
    accuracyAway: base.accuracyAway,
    yellowHome: cardCount(m.home.id, 'Yellow Card'),
    yellowAway: cardCount(m.away.id, 'Yellow Card'),
    redHome: cardCount(m.home.id, 'Red Card'),
    redAway: cardCount(m.away.id, 'Red Card'),
    savesHome: Math.max(0, shotsOnAway - (score.away ?? 0)),
    savesAway: Math.max(0, shotsOnHome - (score.home ?? 0))
  };
}

export function statisticsJson(m, nowMs) {
  const status = matchStatus(m, nowMs);
  if (status.phase === 'pre') {
    return [];
  }
  const stats = rawStats(m, status);
  const entry = (team, side) => ({
    team: teamRef(team),
    statistics: [
      { type: 'Shots on Goal', value: stats[`shotsOn${side}`] },
      { type: 'Shots off Goal', value: stats[`shots${side}`] - stats[`shotsOn${side}`] },
      { type: 'Total Shots', value: stats[`shots${side}`] },
      { type: 'Fouls', value: stats[`fouls${side}`] },
      { type: 'Corner Kicks', value: stats[`corners${side}`] },
      { type: 'Offsides', value: stats[`offsides${side}`] },
      { type: 'Ball Possession', value: `${stats[`possession${side}`]}%` },
      { type: 'Yellow Cards', value: stats[`yellow${side}`] },
      { type: 'Red Cards', value: stats[`red${side}`] },
      { type: 'Goalkeeper Saves', value: stats[`saves${side}`] },
      { type: 'Total passes', value: stats[`passes${side}`] },
      { type: 'Passes accurate', value: Math.round(stats[`passes${side}`] * stats[`accuracy${side}`] / 100) },
      { type: 'Passes %', value: `${stats[`accuracy${side}`]}%` }
    ]
  });
  return [entry(m.home, 'Home'), entry(m.away, 'Away')];
}

function teamColors(team) {
  return {
    player: { primary: team.colorPrimary, number: 'ffffff', border: team.colorPrimary },
    goalkeeper: { primary: 'f1c40f', number: '000000', border: 'f1c40f' }
  };
}

export function lineupsJson(m) {
  const entry = team => ({
    team: { id: team.id, name: team.name, logo: team.logo, colors: teamColors(team) },
    coach: { id: team.coach.id, name: team.coach.name, photo: team.coach.photo },
    formation: team.formation,
    startXI: team.starters.map(({ player, grid }) => ({
      player: { id: player.id, name: player.name, number: player.number, pos: player.positionLetter, grid }
    })),
    substitutes: team.bench.map(player => ({
      player: { id: player.id, name: player.name, number: player.number, pos: player.positionLetter, grid: null }
    }))
  });
  return [entry(m.home), entry(m.away)];
}

export function fixturePlayersJson(m, nowMs) {
  const status = matchStatus(m, nowMs);
  if (status.phase === 'pre') {
    return [];
  }
  const stats = rawStats(m, status);
  const visible = visibleEvents(m, status);
  const elapsedEffective = status.phase === 'post' ? 90 : status.elapsed;
  const entry = (team, side) => {
    const opponentGoals = side === 'Home' ? (scoreAt(m, status).away ?? 0) : (scoreAt(m, status).home ?? 0);
    const subOutAt = new Map();
    const subInAt = new Map();
    for (const event of visible) {
      if (event.type === 'subst' && event.teamId === team.id) {
        subOutAt.set(event.playerId, event.minute);
        subInAt.set(event.assistId, event.minute);
      }
    }
    const participants = [];
    for (const { player } of team.starters) {
      const minutes = Math.min(elapsedEffective, subOutAt.get(player.id) ?? elapsedEffective);
      participants.push({ player, minutes, substitute: false });
    }
    for (const [playerId, minute] of subInAt) {
      participants.push({
        player: world.playersById.get(playerId),
        minutes: Math.max(0, elapsedEffective - minute),
        substitute: true
      });
    }
    return {
      team: { id: team.id, name: team.name, logo: team.logo, update: isoUtc(nowMs) },
      players: participants.map(({ player, minutes, substitute }) => {
        const goals = visible.filter(e => e.type === 'Goal' && e.playerId === player.id).length;
        const assists = visible.filter(e => e.type === 'Goal' && e.assistId === player.id).length;
        const yellow = visible.filter(e => e.detail === 'Yellow Card' && e.playerId === player.id).length;
        const red = visible.filter(e => e.detail === 'Red Card' && e.playerId === player.id).length;
        const rng = rngFor('fixplayer', m.id, player.id);
        const passes = Math.round(pickInt(rng, 15, 70) * minutes / 90);
        const rating = clamp(6.2 + goals * 0.7 + assists * 0.3 - yellow * 0.15 - red * 0.5 + (rng() - 0.5) * 0.8, 4, 10);
        const isGoalkeeper = player.position === 'Goalkeeper';
        return {
          player: { id: player.id, name: player.name, photo: player.photo },
          statistics: [
            {
              games: {
                minutes,
                number: player.number,
                position: player.positionLetter,
                rating: minutes > 0 ? rating.toFixed(2) : null,
                captain: player.slot === 3,
                substitute
              },
              offsides: pickInt(rng, 0, 2),
              shots: { total: goals + pickInt(rng, 0, 2), on: goals },
              goals: {
                total: goals,
                conceded: isGoalkeeper ? opponentGoals : 0,
                assists,
                saves: isGoalkeeper ? stats[`saves${side}`] : null
              },
              passes: { total: passes, key: pickInt(rng, 0, 3), accuracy: String(pickInt(rng, 60, 92)) },
              tackles: { total: pickInt(rng, 0, 5), blocks: pickInt(rng, 0, 2), interceptions: pickInt(rng, 0, 3) },
              duels: { total: pickInt(rng, 4, 18), won: pickInt(rng, 2, 9) },
              dribbles: { attempts: pickInt(rng, 0, 6), success: pickInt(rng, 0, 3), past: null },
              fouls: { drawn: pickInt(rng, 0, 3), committed: pickInt(rng, 0, 3) },
              cards: { yellow, red },
              penalty: { won: null, commited: null, scored: 0, missed: 0, saved: isGoalkeeper ? 0 : null }
            }
          ]
        };
      })
    };
  };
  return [entry(m.home, 'Home'), entry(m.away, 'Away')];
}

export function headToHead(teamA, teamB, limit, nowMs) {
  if (teamA.leagueId !== teamB.leagueId) {
    return [];
  }
  const league = teamA.league;
  const { first } = allowedWindowRange(league, nowMs);
  const result = [];
  for (let w = lastFinishedWindow(league, nowMs); w >= first && result.length < limit; w--) {
    const pairing = matchFor(league, w);
    const ids = [pairing.home.id, pairing.away.id];
    if (ids.includes(teamA.id) && ids.includes(teamB.id)) {
      result.push(match(league, w));
    }
  }
  return result;
}
