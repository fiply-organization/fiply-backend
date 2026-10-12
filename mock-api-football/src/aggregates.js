import { pickInt, rngFor, chance, pick } from './rng.js';
import { lruGet, lruSet } from './lru.js';
import { world } from './world.js';
import { isoUtc, match, leagueRef, distinctPicks } from './simulation.js';
import { finishedWindows, kickoffMs } from './schedule.js';
import { hasLeaguePhase, isTournament, leaguePhaseDescription, slotAt } from './tournaments.js';

const cache = new Map();
const CACHE_LIMIT = 200;

function cached(key, factory) {
  const hit = lruGet(cache, key);
  return hit === undefined ? lruSet(cache, key, factory(), CACHE_LIMIT) : hit;
}

export function finishedSeasonMatches(league, year, nowMs) {
  return finishedWindows(league, year, nowMs).map(w => match(league, w));
}

function finishedSeasonCount(league, year, nowMs) {
  return finishedWindows(league, year, nowMs).length;
}

function tableMatches(league, year, nowMs) {
  const matches = finishedSeasonMatches(league, year, nowMs);
  return isTournament(league) ? matches.filter(m => !slotAt(league, m.w).knockout) : matches;
}

function emptyRow(team) {
  return {
    team,
    points: 0,
    played: { home: 0, away: 0 },
    win: { home: 0, away: 0 },
    draw: { home: 0, away: 0 },
    lose: { home: 0, away: 0 },
    goalsFor: { home: 0, away: 0 },
    goalsAgainst: { home: 0, away: 0 },
    formArr: [],
    lastKickoff: null
  };
}

export function standings(league, year, nowMs) {
  const key = `standings:${league.id}:${year}:${finishedSeasonCount(league, year, nowMs)}`;
  return cached(key, () => {
    const matches = tableMatches(league, year, nowMs);
    const rows = new Map(league.teams.map(team => [team.id, emptyRow(team)]));
    for (const m of matches) {
      const homeRow = rows.get(m.home.id);
      const awayRow = rows.get(m.away.id);
      homeRow.played.home++;
      awayRow.played.away++;
      homeRow.goalsFor.home += m.goalsHome;
      homeRow.goalsAgainst.home += m.goalsAway;
      awayRow.goalsFor.away += m.goalsAway;
      awayRow.goalsAgainst.away += m.goalsHome;
      const kickoff = kickoffMs(m.league, m.w);
      homeRow.lastKickoff = kickoff;
      awayRow.lastKickoff = kickoff;
      if (m.goalsHome > m.goalsAway) {
        homeRow.win.home++;
        awayRow.lose.away++;
        homeRow.points += 3;
        homeRow.formArr.push('W');
        awayRow.formArr.push('L');
      } else if (m.goalsHome < m.goalsAway) {
        awayRow.win.away++;
        homeRow.lose.home++;
        awayRow.points += 3;
        homeRow.formArr.push('L');
        awayRow.formArr.push('W');
      } else {
        homeRow.draw.home++;
        awayRow.draw.away++;
        homeRow.points += 1;
        awayRow.points += 1;
        homeRow.formArr.push('D');
        awayRow.formArr.push('D');
      }
    }
    const ranked = [...rows.values()].sort((a, b) => {
      const gdA = a.goalsFor.home + a.goalsFor.away - a.goalsAgainst.home - a.goalsAgainst.away;
      const gdB = b.goalsFor.home + b.goalsFor.away - b.goalsAgainst.home - b.goalsAgainst.away;
      return b.points - a.points
        || gdB - gdA
        || (b.goalsFor.home + b.goalsFor.away) - (a.goalsFor.home + a.goalsFor.away)
        || a.team.name.localeCompare(b.team.name);
    });
    ranked.forEach((row, index) => {
      row.rank = index + 1;
    });
    return { ranked, byTeam: rows };
  });
}

function rowStats(row, side) {
  const pick = field => (side === 'total' ? field.home + field.away : field[side]);
  return {
    played: pick(row.played),
    win: pick(row.win),
    draw: pick(row.draw),
    lose: pick(row.lose),
    goals: { for: pick(row.goalsFor), against: pick(row.goalsAgainst) }
  };
}

export function standingsJson(league, year, nowMs, teamId) {
  const { ranked } = standings(league, year, nowMs);
  const rows = teamId ? ranked.filter(row => row.team.id === teamId) : ranked;
  const table = rows.map(row => ({
    rank: row.rank,
    team: { id: row.team.id, name: row.team.name, logo: row.team.logo },
    points: row.points,
    goalsDiff: row.goalsFor.home + row.goalsFor.away - row.goalsAgainst.home - row.goalsAgainst.away,
    group: league.name,
    form: row.formArr.slice(-5).join(''),
    status: 'same',
    description: hasLeaguePhase(league)
      ? leaguePhaseDescription(league, row.rank)
      : row.rank <= 2 ? 'Championship Round' : row.rank >= 9 ? 'Relegation' : null,
    all: rowStats(row, 'total'),
    home: rowStats(row, 'home'),
    away: rowStats(row, 'away'),
    update: isoUtc(row.lastKickoff ?? nowMs)
  }));
  return [
    {
      league: {
        id: league.id,
        name: league.name,
        country: league.country.name,
        logo: league.logo,
        flag: league.country.flag,
        season: year,
        standings: [table]
      }
    }
  ];
}

export function playerAggregates(league, year, nowMs) {
  const key = `players:${league.id}:${year}:${finishedSeasonCount(league, year, nowMs)}`;
  return cached(key, () => {
    const matches = finishedSeasonMatches(league, year, nowMs);
    const records = new Map();
    const recordOf = player => {
      if (!records.has(player.id)) {
        records.set(player.id, {
          player,
          appearances: 0,
          lineups: 0,
          minutes: 0,
          goals: 0,
          assists: 0,
          yellow: 0,
          red: 0,
          subIn: 0,
          subOut: 0,
          conceded: 0
        });
      }
      return records.get(player.id);
    };
    for (const m of matches) {
      for (const team of [m.home, m.away]) {
        const concededGoals = team.id === m.home.id ? m.goalsAway : m.goalsHome;
        for (const { player } of team.starters) {
          const record = recordOf(player);
          record.appearances++;
          record.lineups++;
          record.minutes += 90;
          if (player.position === 'Goalkeeper') {
            record.conceded += concededGoals;
          }
        }
      }
      for (const event of m.events) {
        if (event.type === 'Goal' && !event.shootout) {
          recordOf(world.playersById.get(event.playerId)).goals++;
          if (event.assistId !== null) {
            recordOf(world.playersById.get(event.assistId)).assists++;
          }
        } else if (event.detail === 'Yellow Card') {
          recordOf(world.playersById.get(event.playerId)).yellow++;
        } else if (event.detail === 'Red Card') {
          recordOf(world.playersById.get(event.playerId)).red++;
        } else if (event.type === 'subst') {
          const outRecord = recordOf(world.playersById.get(event.playerId));
          outRecord.minutes -= 90 - event.minute;
          outRecord.subOut++;
          const inRecord = recordOf(world.playersById.get(event.assistId));
          inRecord.appearances++;
          inRecord.subIn++;
          inRecord.minutes += 90 - event.minute;
        }
      }
    }
    return records;
  });
}

export function playerProfileJson(player, nowMs) {
  const ageMs = nowMs - Date.parse(player.birthDate);
  return {
    id: player.id,
    name: player.name,
    firstname: player.firstname,
    lastname: player.lastname,
    age: Math.floor(ageMs / (365.25 * 24 * 3600 * 1000)),
    birth: { date: player.birthDate, place: player.birthPlace, country: player.birthCountry },
    nationality: player.nationality,
    height: player.height,
    weight: player.weight,
    injured: false,
    photo: player.photo
  };
}

export function playerSeasonStatisticsJson(player, league, year, nowMs) {
  const aggregates = playerAggregates(league, year, nowMs);
  const record = aggregates.get(player.id) ?? {
    appearances: 0,
    lineups: 0,
    minutes: 0,
    goals: 0,
    assists: 0,
    yellow: 0,
    red: 0,
    subIn: 0,
    subOut: 0,
    conceded: 0
  };
  const rng = rngFor('seasonstats', year, player.id);
  const rating = record.appearances > 0 ? (6.4 + rng() * 0.9 + record.goals * 0.01).toFixed(2) : null;
  const isGoalkeeper = player.position === 'Goalkeeper';
  return {
    team: { id: player.team.id, name: player.team.name, logo: player.team.logo },
    league: leagueRef(league, year, null),
    games: {
      appearences: record.appearances,
      lineups: record.lineups,
      minutes: record.minutes,
      number: player.number,
      position: player.position,
      rating,
      captain: player.slot === 3
    },
    substitutes: { in: record.subIn, out: record.subOut, bench: pickInt(rng, 0, 8) },
    shots: { total: record.goals * 2 + pickInt(rng, 0, 20), on: record.goals + pickInt(rng, 0, 10) },
    goals: {
      total: record.goals,
      conceded: isGoalkeeper ? record.conceded : 0,
      assists: record.assists,
      saves: isGoalkeeper ? record.conceded * 2 + pickInt(rng, 10, 60) : null
    },
    passes: {
      total: record.appearances * pickInt(rng, 18, 55),
      key: record.assists * 2 + pickInt(rng, 0, 15),
      accuracy: pickInt(rng, 60, 90)
    },
    tackles: {
      total: record.appearances * pickInt(rng, 0, 3),
      blocks: pickInt(rng, 0, 12),
      interceptions: pickInt(rng, 0, 25)
    },
    duels: { total: record.appearances * pickInt(rng, 4, 14), won: record.appearances * pickInt(rng, 2, 7) },
    dribbles: { attempts: pickInt(rng, 0, 60), success: pickInt(rng, 0, 35), past: null },
    fouls: { drawn: pickInt(rng, 0, 30), committed: pickInt(rng, 0, 30) },
    cards: { yellow: record.yellow, yellowred: 0, red: record.red },
    penalty: { won: null, commited: null, scored: pickInt(rng, 0, 2), missed: 0, saved: isGoalkeeper ? pickInt(rng, 0, 3) : null }
  };
}

export function rankedPlayers(league, year, nowMs, metric) {
  const aggregates = playerAggregates(league, year, nowMs);
  return [...aggregates.values()]
    .filter(record => record[metric] > 0)
    .sort((a, b) => b[metric] - a[metric] || b.goals - a.goals || b.assists - a.assists || a.player.id - b.player.id)
    .slice(0, 20)
    .map(record => ({
      player: playerProfileJson(record.player, nowMs),
      statistics: [playerSeasonStatisticsJson(record.player, league, year, nowMs)]
    }));
}

const MINUTE_BUCKETS = ['0-15', '16-30', '31-45', '46-60', '61-75', '76-90', '91-105', '106-120'];

function emptyBuckets() {
  const buckets = {};
  for (const key of MINUTE_BUCKETS) {
    buckets[key] = 0;
  }
  return buckets;
}

function bucketOf(minute) {
  return MINUTE_BUCKETS[Math.min(5, Math.floor((Math.max(1, minute) - 1) / 15))];
}

function bucketsJson(buckets) {
  const total = MINUTE_BUCKETS.slice(0, 6).reduce((sum, key) => sum + buckets[key], 0);
  const json = {};
  for (const key of MINUTE_BUCKETS) {
    const isPlayable = MINUTE_BUCKETS.indexOf(key) < 6;
    const value = buckets[key];
    json[key] = {
      total: isPlayable && total > 0 ? value : null,
      percentage: isPlayable && total > 0 ? `${((value / total) * 100).toFixed(2)}%` : null
    };
  }
  return json;
}

export function teamStatisticsJson(league, year, team, nowMs) {
  const key = `teamstats:${league.id}:${year}:${team.id}:${finishedSeasonCount(league, year, nowMs)}`;
  return cached(key, () => {
    const matches = finishedSeasonMatches(league, year, nowMs).filter(
      m => m.home.id === team.id || m.away.id === team.id
    );
    const played = { home: 0, away: 0 };
    const wins = { home: 0, away: 0 };
    const draws = { home: 0, away: 0 };
    const loses = { home: 0, away: 0 };
    const goalsFor = { home: 0, away: 0 };
    const goalsAgainst = { home: 0, away: 0 };
    const cleanSheet = { home: 0, away: 0 };
    const failedToScore = { home: 0, away: 0 };
    const minutesFor = emptyBuckets();
    const minutesAgainst = emptyBuckets();
    const yellowBuckets = emptyBuckets();
    const redBuckets = emptyBuckets();
    const underOverFor = {};
    const underOverAgainst = {};
    for (const threshold of ['0.5', '1.5', '2.5', '3.5', '4.5']) {
      underOverFor[threshold] = { over: 0, under: 0 };
      underOverAgainst[threshold] = { over: 0, under: 0 };
    }
    let form = '';
    const streak = { wins: 0, draws: 0, loses: 0 };
    const current = { wins: 0, draws: 0, loses: 0 };
    const biggestWins = { home: null, away: null };
    const biggestLoses = { home: null, away: null };
    const biggestGoalsFor = { home: 0, away: 0 };
    const biggestGoalsAgainst = { home: 0, away: 0 };
    let penaltyScored = 0;
    for (const m of matches) {
      const side = m.home.id === team.id ? 'home' : 'away';
      const scored = side === 'home' ? m.goalsHome : m.goalsAway;
      const conceded = side === 'home' ? m.goalsAway : m.goalsHome;
      played[side]++;
      goalsFor[side] += scored;
      goalsAgainst[side] += conceded;
      if (conceded === 0) {
        cleanSheet[side]++;
      }
      if (scored === 0) {
        failedToScore[side]++;
      }
      biggestGoalsFor[side] = Math.max(biggestGoalsFor[side], scored);
      biggestGoalsAgainst[side] = Math.max(biggestGoalsAgainst[side], conceded);
      let result;
      if (scored > conceded) {
        wins[side]++;
        result = 'W';
        const margin = scored - conceded;
        if (!biggestWins[side] || margin > biggestWins[side].margin) {
          biggestWins[side] = { margin, score: `${m.goalsHome}-${m.goalsAway}` };
        }
      } else if (scored < conceded) {
        loses[side]++;
        result = 'L';
        const margin = conceded - scored;
        if (!biggestLoses[side] || margin > biggestLoses[side].margin) {
          biggestLoses[side] = { margin, score: `${m.goalsHome}-${m.goalsAway}` };
        }
      } else {
        draws[side]++;
        result = 'D';
      }
      form += result;
      current.wins = result === 'W' ? current.wins + 1 : 0;
      current.draws = result === 'D' ? current.draws + 1 : 0;
      current.loses = result === 'L' ? current.loses + 1 : 0;
      streak.wins = Math.max(streak.wins, current.wins);
      streak.draws = Math.max(streak.draws, current.draws);
      streak.loses = Math.max(streak.loses, current.loses);
      for (const threshold of Object.keys(underOverFor)) {
        const limit = Number(threshold);
        underOverFor[threshold][scored > limit ? 'over' : 'under']++;
        underOverAgainst[threshold][conceded > limit ? 'over' : 'under']++;
      }
      for (const event of m.events) {
        const ours = event.teamId === team.id;
        if (event.type === 'Goal' && !event.shootout) {
          const bucket = bucketOf(event.minute);
          if (ours) {
            minutesFor[bucket]++;
            if (event.detail === 'Penalty') {
              penaltyScored++;
            }
          } else {
            minutesAgainst[bucket]++;
          }
        } else if (ours && event.detail === 'Yellow Card') {
          yellowBuckets[bucketOf(event.minute)]++;
        } else if (ours && event.detail === 'Red Card') {
          redBuckets[bucketOf(event.minute)]++;
        }
      }
    }
    const totalPlayed = played.home + played.away;
    const average = (value, count) => (count > 0 ? (value / count).toFixed(1) : '0.0');
    const homeAwayTotal = field => ({ home: field.home, away: field.away, total: field.home + field.away });
    return {
      league: leagueRef(league, year, null),
      team: { id: team.id, name: team.name, logo: team.logo },
      form,
      fixtures: {
        played: homeAwayTotal(played),
        wins: homeAwayTotal(wins),
        draws: homeAwayTotal(draws),
        loses: homeAwayTotal(loses)
      },
      goals: {
        for: {
          total: homeAwayTotal(goalsFor),
          average: {
            home: average(goalsFor.home, played.home),
            away: average(goalsFor.away, played.away),
            total: average(goalsFor.home + goalsFor.away, totalPlayed)
          },
          minute: bucketsJson(minutesFor),
          under_over: underOverFor
        },
        against: {
          total: homeAwayTotal(goalsAgainst),
          average: {
            home: average(goalsAgainst.home, played.home),
            away: average(goalsAgainst.away, played.away),
            total: average(goalsAgainst.home + goalsAgainst.away, totalPlayed)
          },
          minute: bucketsJson(minutesAgainst),
          under_over: underOverAgainst
        }
      },
      biggest: {
        streak,
        wins: { home: biggestWins.home?.score ?? null, away: biggestWins.away?.score ?? null },
        loses: { home: biggestLoses.home?.score ?? null, away: biggestLoses.away?.score ?? null },
        goals: {
          for: { home: biggestGoalsFor.home, away: biggestGoalsFor.away },
          against: { home: biggestGoalsAgainst.home, away: biggestGoalsAgainst.away }
        }
      },
      clean_sheet: homeAwayTotal(cleanSheet),
      failed_to_score: homeAwayTotal(failedToScore),
      penalty: {
        scored: { total: penaltyScored, percentage: penaltyScored > 0 ? '100.00%' : '0%' },
        missed: { total: 0, percentage: '0%' },
        total: penaltyScored
      },
      lineups: [{ formation: team.formation, played: totalPlayed }],
      cards: { yellow: bucketsJson(yellowBuckets), red: bucketsJson(redBuckets) }
    };
  });
}

const INJURY_REASONS = ['Muscle Injury', 'Knee Injury', 'Ankle Injury', 'Illness', 'Suspended', 'Knock'];

export function injuriesForMatch(m, nowMs) {
  const rng = rngFor('injuries', m.id);
  const kickoff = kickoffMs(m.league, m.w);
  const entries = [];
  for (const team of [m.home, m.away]) {
    const count = pickInt(rng, 0, 2);
    for (const player of distinctPicks(rng, team.players, count)) {
      entries.push({
        player: {
          id: player.id,
          name: player.name,
          photo: player.photo,
          type: chance(rng, 0.6) ? 'Missing Fixture' : 'Questionable',
          reason: pick(rng, INJURY_REASONS)
        },
        team: { id: team.id, name: team.name, logo: team.logo },
        fixture: {
          id: m.id,
          timezone: 'UTC',
          date: isoUtc(kickoff),
          timestamp: Math.floor(kickoff / 1000)
        },
        league: {
          id: m.league.id,
          season: new Date(kickoff).getUTCFullYear(),
          name: m.league.name,
          country: m.league.country.name,
          logo: m.league.logo,
          flag: m.league.country.flag
        }
      });
    }
  }
  return entries;
}

export function trophiesFor(team, nowMs) {
  const previousYear = new Date(nowMs).getUTCFullYear() - 1;
  const league = team.league;
  const { ranked } = standings(league, previousYear, nowMs);
  const row = ranked.find(entry => entry.team.id === team.id);
  if (!row || row.rank > 2) {
    return [];
  }
  return [
    {
      league: league.name,
      country: league.country.name,
      season: String(previousYear),
      place: row.rank === 1 ? 'Winner' : '2nd Place'
    }
  ];
}
