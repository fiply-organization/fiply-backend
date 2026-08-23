import { rngFor } from './rng.js';
import { isoUtc, lambdas, leagueRef, matchStatus, scoreAt } from './simulation.js';
import { kickoffMs, seasonOf } from './schedule.js';

export const BOOKMAKERS = [
  { id: 8, name: 'Bet365' },
  { id: 16, name: 'Unibet' },
  { id: 11, name: '1xBet' }
];

export const BETS = [
  { id: 1, name: 'Match Winner' },
  { id: 5, name: 'Goals Over/Under' },
  { id: 8, name: 'Both Teams Score' }
];

function poissonPmf(lambda, k) {
  let value = Math.exp(-lambda);
  for (let i = 1; i <= k; i++) {
    value *= lambda / i;
  }
  return value;
}

export function probabilities(m) {
  const rates = lambdas(m.home, m.away);
  let pHome = 0;
  let pDraw = 0;
  let pAway = 0;
  let pOver = 0;
  for (let h = 0; h <= 6; h++) {
    for (let a = 0; a <= 6; a++) {
      const p = poissonPmf(rates.home, h) * poissonPmf(rates.away, a);
      if (h > a) {
        pHome += p;
      } else if (h === a) {
        pDraw += p;
      } else {
        pAway += p;
      }
      if (h + a > 2.5) {
        pOver += p;
      }
    }
  }
  const total = pHome + pDraw + pAway;
  const pBtts = (1 - poissonPmf(rates.home, 0)) * (1 - poissonPmf(rates.away, 0));
  return {
    home: pHome / total,
    draw: pDraw / total,
    away: pAway / total,
    over25: pOver / total,
    btts: pBtts,
    lambdaTotal: rates.home + rates.away
  };
}

function oddOf(probability, rng) {
  const margin = 1.06;
  const jitter = (rng() - 0.5) * 0.08;
  const odd = Math.min(25, Math.max(1.01, 1 / (probability * margin) + jitter));
  return odd.toFixed(2);
}

function bookmakerBets(m, bookmaker, betFilter) {
  const probs = probabilities(m);
  const rng = rngFor('odds', m.id, bookmaker.id);
  const bets = [
    {
      id: 1,
      name: 'Match Winner',
      values: [
        { value: 'Home', odd: oddOf(probs.home, rng) },
        { value: 'Draw', odd: oddOf(probs.draw, rng) },
        { value: 'Away', odd: oddOf(probs.away, rng) }
      ]
    },
    {
      id: 5,
      name: 'Goals Over/Under',
      values: [
        { value: 'Over 2.5', odd: oddOf(probs.over25, rng) },
        { value: 'Under 2.5', odd: oddOf(1 - probs.over25, rng) }
      ]
    },
    {
      id: 8,
      name: 'Both Teams Score',
      values: [
        { value: 'Yes', odd: oddOf(probs.btts, rng) },
        { value: 'No', odd: oddOf(1 - probs.btts, rng) }
      ]
    }
  ];
  return betFilter ? bets.filter(bet => bet.id === betFilter) : bets;
}

export function prematchOddsJson(m, nowMs, bookmakerFilter, betFilter) {
  const kickoff = kickoffMs(m.league, m.w);
  const bookmakers = (bookmakerFilter ? BOOKMAKERS.filter(b => b.id === bookmakerFilter) : BOOKMAKERS)
    .map(bookmaker => ({ ...bookmaker, bets: bookmakerBets(m, bookmaker, betFilter) }));
  return {
    league: leagueRef(m.league, seasonOf(m.league, m.w), null),
    fixture: {
      id: m.id,
      timezone: 'UTC',
      date: isoUtc(kickoff),
      timestamp: Math.floor(kickoff / 1000)
    },
    update: isoUtc(Math.floor(nowMs / 600000) * 600000),
    bookmakers
  };
}

export function liveOddsJson(m, nowMs, betFilter) {
  const status = matchStatus(m, nowMs);
  const score = scoreAt(m, status);
  const probs = probabilities(m);
  const diff = (score.home ?? 0) - (score.away ?? 0);
  const progress = (status.elapsed ?? 0) / 90;
  const shift = diff * (0.6 + 1.2 * progress);
  const weightHome = probs.home * Math.exp(shift);
  const weightAway = probs.away * Math.exp(-shift);
  const weightDraw = probs.draw * Math.exp(-Math.abs(diff) * 0.6);
  const total = weightHome + weightAway + weightDraw;
  const rng = rngFor('liveodds', m.id, status.elapsed ?? 0);
  const bets = [
    {
      id: 59,
      name: 'Fulltime Result',
      values: [
        { value: 'Home', odd: oddOf(weightHome / total, rng), handicap: null, main: null, suspended: false },
        { value: 'Draw', odd: oddOf(weightDraw / total, rng), handicap: null, main: null, suspended: false },
        { value: 'Away', odd: oddOf(weightAway / total, rng), handicap: null, main: null, suspended: false }
      ]
    },
    {
      id: 36,
      name: 'Over/Under Line',
      values: [
        { value: 'Over', odd: oddOf(0.5, rng), handicap: '2.5', main: true, suspended: false },
        { value: 'Under', odd: oddOf(0.5, rng), handicap: '2.5', main: true, suspended: status.short === 'HT' }
      ]
    }
  ];
  return {
    fixture: {
      id: m.id,
      status: {
        long: status.long,
        elapsed: status.elapsed,
        seconds: `${status.elapsed}:00`
      }
    },
    league: { id: m.league.id, season: seasonOf(m.league, m.w) },
    teams: {
      home: { id: m.home.id, goals: score.home },
      away: { id: m.away.id, goals: score.away }
    },
    status: { stopped: status.short === 'HT', blocked: false, finished: false },
    update: isoUtc(nowMs),
    odds: betFilter ? bets.filter(bet => bet.id === betFilter) : bets
  };
}
