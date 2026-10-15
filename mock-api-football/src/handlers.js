import { config } from './config.js';
import { isTournament, roundLabelsOf } from './tournaments.js';
import { world, ageOf, transfersFor, sidelinedFor } from './world.js';
import {
  allowedWindowRange,
  kickoffMs,
  lineupsPublishedAt,
  liveWindows,
  matchFor,
  parseFixtureId,
  roundLabel,
  ROUNDS_PER_SEASON,
  seasonOf,
  seasonWindows,
  seasonYears,
  statusAt,
  windowAt,
  windowsInRange
} from './schedule.js';
import {
  eventsJson,
  fixtureJson,
  fixturePlayersJson,
  headToHead,
  isoUtc,
  lineupsJson,
  match,
  matchStatus,
  statisticsJson
} from './simulation.js';
import {
  injuriesForMatch,
  playerProfileJson,
  playerSeasonStatisticsJson,
  rankedPlayers,
  standingsJson,
  teamStatisticsJson,
  trophiesFor
} from './aggregates.js';
import { BETS, BOOKMAKERS, liveOddsJson, prematchOddsJson, probabilities } from './odds.js';

function envelope(get, params, response, paging) {
  return {
    get,
    parameters: Object.keys(params).length > 0 ? params : [],
    errors: [],
    results: Array.isArray(response) ? response.length : response === null ? 0 : 1,
    paging: paging ?? { current: 1, total: 1 },
    response
  };
}

function failure(get, params, errors) {
  return {
    get,
    parameters: Object.keys(params).length > 0 ? params : [],
    errors,
    results: 0,
    paging: { current: 1, total: 1 },
    response: []
  };
}

function requireParams(get, params, names) {
  for (const name of names) {
    if (!params[name]) {
      return failure(get, params, { required: `The ${name} field is required.` });
    }
  }
  return null;
}

function rejectPage(get, params) {
  return params.page === undefined ? null : failure(get, params, { page: 'The Page field do not exist.' });
}

function paginate(items, params, perPage) {
  const requested = Math.max(1, Number(params.page ?? '1') || 1);
  const total = Math.max(1, Math.ceil(items.length / perPage));
  const current = Math.min(requested, total);
  return {
    slice: items.slice((current - 1) * perPage, current * perPage),
    paging: { current, total }
  };
}

function int(value) {
  const parsed = Number(value);
  return Number.isInteger(parsed) ? parsed : null;
}

function positiveCount(value) {
  const parsed = int(value);
  return parsed === null || parsed < 1 ? null : Math.min(99, parsed);
}

function containsIgnoreCase(haystack, needle) {
  return haystack.toLowerCase().includes(needle.toLowerCase());
}

function equalsIgnoreCase(a, b) {
  return a != null && b != null && a.toLowerCase() === b.toLowerCase();
}

function currentSeason(nowMs) {
  return new Date(nowMs).getUTCFullYear();
}

function seasonEntries(league, nowMs, seasonFilter, currentOnly) {
  const [previous, current] = seasonYears(nowMs);
  return [previous, current]
    .filter(year => (seasonFilter ? year === seasonFilter : true))
    .filter(year => (currentOnly ? year === current : true))
    .map(year => ({
      year,
      start: `${year}-01-01`,
      end: `${year}-12-31`,
      current: year === current,
      coverage: {
        fixtures: {
          events: true,
          lineups: true,
          statistics_fixtures: true,
          statistics_players: true
        },
        standings: league.kind !== 'cup',
        players: true,
        top_scorers: true,
        top_assists: true,
        top_cards: true,
        injuries: true,
        predictions: true,
        odds: true
      }
    }));
}

function leagueJson(league, nowMs, seasonFilter, currentOnly) {
  return {
    league: { id: league.id, name: league.name, type: league.type, logo: league.logo },
    country: league.country,
    seasons: seasonEntries(league, nowMs, seasonFilter, currentOnly)
  };
}

function teamJson(team) {
  return {
    team: {
      id: team.id,
      name: team.name,
      code: team.code,
      country: team.country.name,
      founded: team.founded,
      national: team.national,
      logo: team.logo
    },
    venue: team.venue
  };
}

function dayRangeMs(date) {
  const start = Date.parse(`${date}T00:00:00Z`);
  if (Number.isNaN(start)) {
    return null;
  }
  return [start, start + 24 * 3600 * 1000 - 1];
}

function selectFixtureMatches(params, nowMs) {
  if (params.id) {
    const parsed = parseFixtureId(int(params.id), nowMs);
    return parsed ? [match(parsed.league, parsed.w)] : [];
  }
  if (params.ids) {
    return params.ids
      .split('-')
      .map(value => parseFixtureId(int(value), nowMs))
      .filter(Boolean)
      .map(({ league, w }) => match(league, w));
  }
  if (params.live) {
    const leagueIds = params.live === 'all' ? null : params.live.split('-').map(Number);
    return liveWindows(nowMs)
      .filter(({ league }) => (leagueIds ? leagueIds.includes(league.id) : true))
      .map(({ league, w }) => match(league, w));
  }
  const team = params.team ? world.teamsById.get(int(params.team)) : null;
  if (params.team && !team) {
    return [];
  }
  let leagues = world.leagues;
  if (team) {
    leagues = team.competitions;
  } else if (params.league) {
    const league = world.leagueById(int(params.league));
    if (!league) {
      return [];
    }
    leagues = [league];
  }
  const season = params.season ? int(params.season) : null;
  const matches = [];
  for (const league of leagues) {
    let windows;
    if (params.date) {
      const range = dayRangeMs(params.date);
      windows = range ? windowsInRange(league, range[0], range[1], nowMs) : [];
    } else if (params.from || params.to) {
      const allowed = allowedWindowRange(league, nowMs);
      const fromMs = params.from ? dayRangeMs(params.from)?.[0] : kickoffMs(league, allowed.first);
      const toMs = params.to ? dayRangeMs(params.to)?.[1] : kickoffMs(league, allowed.last);
      windows = fromMs !== undefined && toMs !== undefined ? windowsInRange(league, fromMs, toMs, nowMs) : [];
    } else {
      windows = seasonWindows(league, season ?? currentSeason(nowMs), nowMs);
    }
    for (const w of windows) {
      if (team) {
        const pairing = matchFor(league, w);
        if (pairing.home.id !== team.id && pairing.away.id !== team.id) {
          continue;
        }
      }
      matches.push(match(league, w));
    }
  }
  return matches;
}

function applyFixtureFilters(matches, params, nowMs) {
  let filtered = matches;
  if (params.season) {
    const season = int(params.season);
    filtered = filtered.filter(m => seasonOf(m.league, m.w) === season);
  }
  if (params.round) {
    filtered = filtered.filter(m => roundLabel(m.round) === params.round);
  }
  if (params.status) {
    const wanted = params.status.split('-');
    filtered = filtered.filter(m => wanted.includes(matchStatus(m, nowMs).short));
  }
  filtered = [...filtered].sort((a, b) => kickoffMs(a.league, a.w) - kickoffMs(b.league, b.w));
  if (params.last) {
    const count = positiveCount(params.last);
    filtered = count === null
      ? []
      : filtered.filter(m => matchStatus(m, nowMs).phase === 'post').slice(-count).reverse();
  } else if (params.next) {
    const count = positiveCount(params.next);
    filtered = count === null
      ? []
      : filtered.filter(m => matchStatus(m, nowMs).phase === 'pre').slice(0, count);
  }
  return filtered;
}

function fixtureFromParam(get, params, nowMs) {
  const guard = requireParams(get, params, ['fixture']);
  if (guard) {
    return { error: guard };
  }
  const parsed = parseFixtureId(int(params.fixture), nowMs);
  if (!parsed) {
    return { error: envelope(get, params, []) };
  }
  return { match: match(parsed.league, parsed.w) };
}

function fixtureWithDetailsJson(m, nowMs) {
  return {
    ...fixtureJson(m, nowMs),
    events: eventsJson(m, nowMs),
    lineups: lineupsPublishedAt(m.league, m.w, nowMs) ? lineupsJson(m) : [],
    statistics: statisticsJson(m, nowMs)
  };
}

function playersWithStatistics(players, params, nowMs, league) {
  const season = params.season ? int(params.season) : currentSeason(nowMs);
  return players.map(player => ({
    player: playerProfileJson(player, nowMs),
    statistics: [playerSeasonStatisticsJson(player, league ?? player.team.league, season, nowMs)]
  }));
}

function upcomingMatches(leagues, nowMs, horizonMs) {
  const matches = [];
  for (const league of leagues) {
    for (const w of windowsInRange(league, nowMs, nowMs + horizonMs, nowMs)) {
      if (statusAt(league, w, nowMs).phase === 'pre') {
        matches.push(match(league, w));
      }
    }
  }
  return matches.sort((a, b) => kickoffMs(a.league, a.w) - kickoffMs(b.league, b.w));
}

function injuryCandidateMatches(params, nowMs) {
  if (params.fixture) {
    const parsed = parseFixtureId(int(params.fixture), nowMs);
    return parsed ? [match(parsed.league, parsed.w)] : [];
  }
  if (params.ids) {
    return params.ids
      .split('-')
      .map(value => parseFixtureId(int(value), nowMs))
      .filter(Boolean)
      .map(({ league, w }) => match(league, w));
  }
  const team = params.team ? world.teamsById.get(int(params.team)) : null;
  const player = params.player ? world.playersById.get(int(params.player)) : null;
  const league = params.league ? world.leagueById(int(params.league)) : null;
  const scopeLeagues = team ? [team.league] : player ? [player.team.league] : league ? [league] : world.leagues;
  let matches;
  if (params.date) {
    const range = dayRangeMs(params.date);
    matches = range
      ? scopeLeagues.flatMap(l => windowsInRange(l, range[0], range[1], nowMs).map(w => match(l, w)))
      : [];
  } else {
    matches = scopeLeagues.flatMap(l =>
      windowsInRange(l, nowMs - 2 * 24 * 3600 * 1000, nowMs + 7 * 24 * 3600 * 1000, nowMs).map(w => match(l, w))
    );
  }
  if (team) {
    matches = matches.filter(m => m.home.id === team.id || m.away.id === team.id);
  }
  if (player) {
    matches = matches.filter(m => m.home.id === player.teamId || m.away.id === player.teamId);
  }
  if (params.season) {
    const season = int(params.season);
    matches = matches.filter(m => seasonOf(m.league, m.w) === season);
  }
  return matches;
}

function coachJson(coach, nowMs) {
  const team = coach.team;
  const league = team.league;
  const teamIndex = league.teams.indexOf(team);
  const previousTeam = league.teams[(teamIndex + 1) % league.teams.length];
  const year = currentSeason(nowMs);
  return {
    id: coach.id,
    name: coach.name,
    firstname: coach.firstname,
    lastname: coach.lastname,
    age: ageOf(coach.birthDate, nowMs),
    birth: { date: coach.birthDate, place: coach.birthPlace, country: coach.birthCountry },
    nationality: coach.nationality,
    height: coach.height,
    weight: coach.weight,
    photo: coach.photo,
    team: { id: team.id, name: team.name, logo: team.logo },
    career: [
      { team: { id: team.id, name: team.name, logo: team.logo }, start: `${year - 3}-07-01`, end: null },
      {
        team: { id: previousTeam.id, name: previousTeam.name, logo: previousTeam.logo },
        start: `${year - 6}-07-01`,
        end: `${year - 3}-06-30`
      }
    ]
  };
}

function predictionJson(m, nowMs) {
  const probs = probabilities(m);
  const year = seasonOf(m.league, m.w);
  const winnerTeam = probs.home >= probs.away ? m.home : m.away;
  const closeCall = Math.abs(probs.home - probs.away) < 0.1;
  const percent = {
    home: `${Math.round(probs.home * 100)}%`,
    draw: `${Math.round(probs.draw * 100)}%`,
    away: `${100 - Math.round(probs.home * 100) - Math.round(probs.draw * 100)}%`
  };
  const teamBlock = team => {
    const stats = teamStatisticsJson(m.league, year, team, nowMs);
    const last5Form = stats.form.slice(-5);
    const attack = `${Math.round(Math.min(99, team.strength * 55))}%`;
    const defence = `${Math.round(Math.min(99, 110 - team.strength * 45))}%`;
    const totalFor = stats.goals.for.total.total;
    const totalAgainst = stats.goals.against.total.total;
    const playedTotal = Math.max(1, stats.fixtures.played.total);
    return {
      id: team.id,
      name: team.name,
      logo: team.logo,
      last_5: {
        form: last5Form,
        att: attack,
        def: defence,
        goals: {
          for: { total: totalFor, average: Number((totalFor / playedTotal).toFixed(1)) },
          against: { total: totalAgainst, average: Number((totalAgainst / playedTotal).toFixed(1)) }
        }
      },
      league: {
        form: stats.form,
        fixtures: stats.fixtures,
        goals: {
          for: { total: stats.goals.for.total, average: stats.goals.for.average },
          against: { total: stats.goals.against.total, average: stats.goals.against.average }
        },
        biggest: { streak: stats.biggest.streak, wins: stats.biggest.wins, loses: stats.biggest.loses },
        clean_sheet: stats.clean_sheet,
        failed_to_score: stats.failed_to_score
      }
    };
  };
  const pairPercent = (a, b) => {
    const share = Math.round((a / (a + b)) * 100);
    return { home: `${share}%`, away: `${100 - share}%` };
  };
  return {
    predictions: {
      winner: {
        id: winnerTeam.id,
        name: winnerTeam.name,
        comment: closeCall ? 'Win or draw' : null
      },
      win_or_draw: closeCall,
      under_over: probs.lambdaTotal > 2.8 ? '+2.5' : '-3.5',
      goals: { home: '-2.5', away: '-1.5' },
      advice: closeCall ? `Double chance : draw or ${winnerTeam.name}` : `Winner : ${winnerTeam.name}`,
      percent
    },
    league: {
      id: m.league.id,
      name: m.league.name,
      country: m.league.country.name,
      logo: m.league.logo,
      flag: m.league.country.flag,
      season: year
    },
    teams: { home: teamBlock(m.home), away: teamBlock(m.away) },
    comparison: {
      form: pairPercent(m.home.strength, m.away.strength),
      att: pairPercent(m.home.strength, m.away.strength),
      def: pairPercent(m.away.strength, m.home.strength),
      poisson_distribution: pairPercent(probs.home, probs.away),
      h2h: { home: '50%', away: '50%' },
      goals: pairPercent(probs.home, probs.away),
      total: pairPercent(m.home.strength, m.away.strength)
    },
    h2h: headToHead(m.home, m.away, 5, nowMs).map(meeting => fixtureJson(meeting, nowMs))
  };
}

export const routes = {
  '/status': (params, nowMs, ctx) =>
    envelope('status', params, {
      account: { firstname: 'Mock', lastname: 'User', email: 'mock@fiply.local' },
      subscription: {
        plan: 'Mock Unlimited',
        end: `${currentSeason(nowMs) + 1}-12-31`,
        active: true
      },
      requests: { current: ctx.requestsToday, limit_day: config.dailyLimit }
    }),

  '/timezone': params =>
    envelope('timezone', params, [
      'UTC',
      'Europe/Warsaw',
      'Europe/London',
      'Europe/Berlin',
      'America/New_York',
      'Asia/Tokyo'
    ]),

  '/countries': params => {
    let countries = world.countries;
    if (params.name) {
      countries = countries.filter(country => equalsIgnoreCase(country.name, params.name));
    }
    if (params.code) {
      countries = countries.filter(country => equalsIgnoreCase(country.code, params.code));
    }
    if (params.search) {
      countries = countries.filter(country => containsIgnoreCase(country.name, params.search));
    }
    return envelope('countries', params, countries);
  },

  '/leagues': (params, nowMs) => {
    const pageRejected = rejectPage('leagues', params);
    if (pageRejected) {
      return pageRejected;
    }
    let leagues = world.leagues;
    if (params.id) {
      leagues = leagues.filter(league => league.id === int(params.id));
    }
    if (params.name) {
      leagues = leagues.filter(league => equalsIgnoreCase(league.name, params.name));
    }
    if (params.country) {
      leagues = leagues.filter(league => equalsIgnoreCase(league.country.name, params.country));
    }
    if (params.code) {
      leagues = leagues.filter(league => equalsIgnoreCase(league.country.code, params.code));
    }
    if (params.type) {
      leagues = leagues.filter(league => equalsIgnoreCase(league.type, params.type));
    }
    if (params.team) {
      const team = world.teamsById.get(int(params.team));
      leagues = team ? leagues.filter(league => team.competitions.includes(league)) : [];
    }
    if (params.search) {
      leagues = leagues.filter(league => containsIgnoreCase(league.name, params.search));
    }
    const seasonFilter = params.season ? int(params.season) : null;
    if (seasonFilter && !seasonYears(nowMs).includes(seasonFilter)) {
      leagues = [];
    }
    const currentOnly = params.current === 'true';
    return envelope(
      'leagues',
      params,
      leagues.map(league => leagueJson(league, nowMs, seasonFilter, currentOnly))
    );
  },

  '/leagues/seasons': (params, nowMs) => envelope('leagues/seasons', params, seasonYears(nowMs)),

  '/teams': params => {
    let teams = world.allTeams;
    if (params.id) {
      teams = teams.filter(team => team.id === int(params.id));
    }
    if (params.name) {
      teams = teams.filter(team => equalsIgnoreCase(team.name, params.name));
    }
    if (params.league) {
      teams = teams.filter(team => team.competitions.some(league => league.id === int(params.league)));
    }
    if (params.country) {
      teams = teams.filter(team => equalsIgnoreCase(team.country.name, params.country));
    }
    if (params.code) {
      teams = teams.filter(team => equalsIgnoreCase(team.country.code, params.code));
    }
    if (params.venue) {
      teams = teams.filter(team => team.venue.id === int(params.venue));
    }
    if (params.search) {
      teams = teams.filter(team => containsIgnoreCase(team.name, params.search));
    }
    return envelope('teams', params, teams.map(teamJson));
  },

  '/teams/countries': params => envelope('teams/countries', params, world.countries),

  '/teams/statistics': (params, nowMs) => {
    const guard = requireParams('teams/statistics', params, ['league', 'season', 'team']);
    if (guard) {
      return guard;
    }
    const league = world.leagueById(int(params.league));
    const team = world.teamsById.get(int(params.team));
    const season = int(params.season);
    if (!league || !team || !team.competitions.includes(league) || !seasonYears(nowMs).includes(season)) {
      return envelope('teams/statistics', params, null);
    }
    return envelope('teams/statistics', params, teamStatisticsJson(league, season, team, nowMs));
  },

  '/teams/seasons': (params, nowMs) => {
    const guard = requireParams('teams/seasons', params, ['team']);
    return guard ?? envelope('teams/seasons', params, seasonYears(nowMs));
  },

  '/venues': params => {
    let venues = world.allTeams.map(team => team.venue);
    if (params.id) {
      venues = venues.filter(venue => venue.id === int(params.id));
    }
    if (params.name) {
      venues = venues.filter(venue => equalsIgnoreCase(venue.name, params.name));
    }
    if (params.city) {
      venues = venues.filter(venue => equalsIgnoreCase(venue.city, params.city));
    }
    if (params.country) {
      venues = venues.filter(venue => equalsIgnoreCase(venue.country, params.country));
    }
    if (params.search) {
      venues = venues.filter(venue => containsIgnoreCase(venue.name, params.search));
    }
    return envelope('venues', params, venues);
  },

  '/standings': (params, nowMs) => {
    const guard = requireParams('standings', params, ['league', 'season']);
    if (guard) {
      return guard;
    }
    const league = world.leagueById(int(params.league));
    if (!league || league.kind === 'cup' || !seasonYears(nowMs).includes(int(params.season))) {
      return envelope('standings', params, []);
    }
    const teamId = params.team ? int(params.team) : null;
    return envelope('standings', params, standingsJson(league, int(params.season), nowMs, teamId));
  },

  '/fixtures': (params, nowMs) => {
    const pageRejected = rejectPage('fixtures', params);
    if (pageRejected) {
      return pageRejected;
    }
    if (Object.keys(params).length === 0) {
      return failure('fixtures', params, { required: 'At least one parameter is required.' });
    }
    const matches = applyFixtureFilters(selectFixtureMatches(params, nowMs), params, nowMs);
    const withDetails = Boolean(params.id || params.ids);
    return envelope(
      'fixtures',
      params,
      matches.map(m => (withDetails ? fixtureWithDetailsJson(m, nowMs) : fixtureJson(m, nowMs)))
    );
  },

  '/fixtures/rounds': (params, nowMs) => {
    const guard = requireParams('fixtures/rounds', params, ['league', 'season']);
    if (guard) {
      return guard;
    }
    const league = world.leagueById(int(params.league));
    if (!league) {
      return envelope('fixtures/rounds', params, []);
    }
    if (isTournament(league)) {
      const played = seasonWindows(league, int(params.season), nowMs).map(w => matchFor(league, w).round);
      const labels = roundLabelsOf(league).filter(label => played.includes(label));
      return envelope('fixtures/rounds', params, params.current === 'true' ? labels.slice(-1) : labels);
    }
    if (params.current === 'true') {
      const pairing = matchFor(league, windowAt(league, nowMs));
      return envelope('fixtures/rounds', params, [roundLabel(pairing.round)]);
    }
    const labels = [];
    for (let round = 1; round <= ROUNDS_PER_SEASON; round++) {
      labels.push(roundLabel(round));
    }
    return envelope('fixtures/rounds', params, labels);
  },

  '/fixtures/headtohead': (params, nowMs) => {
    const guard = requireParams('fixtures/headtohead', params, ['h2h']);
    if (guard) {
      return guard;
    }
    const [firstId, secondId] = params.h2h.split('-').map(Number);
    const teamA = world.teamsById.get(firstId);
    const teamB = world.teamsById.get(secondId);
    if (!teamA || !teamB) {
      return envelope('fixtures/headtohead', params, []);
    }
    const limit = Math.min(20, params.last ? int(params.last) ?? 10 : 10);
    const meetings = headToHead(teamA, teamB, limit, nowMs).map(m => fixtureJson(m, nowMs));
    return envelope('fixtures/headtohead', params, meetings);
  },

  '/fixtures/events': (params, nowMs) => {
    const { error, match: m } = fixtureFromParam('fixtures/events', params, nowMs);
    if (error) {
      return error;
    }
    let events = eventsJson(m, nowMs);
    if (params.team) {
      events = events.filter(event => event.team.id === int(params.team));
    }
    if (params.player) {
      events = events.filter(event => event.player.id === int(params.player));
    }
    if (params.type) {
      events = events.filter(event => equalsIgnoreCase(event.type, params.type));
    }
    return envelope('fixtures/events', params, events);
  },

  '/fixtures/lineups': (params, nowMs) => {
    const { error, match: m } = fixtureFromParam('fixtures/lineups', params, nowMs);
    if (error) {
      return error;
    }
    if (!lineupsPublishedAt(m.league, m.w, nowMs)) {
      return envelope('fixtures/lineups', params, []);
    }
    let lineups = lineupsJson(m);
    if (params.team) {
      lineups = lineups.filter(entry => entry.team.id === int(params.team));
    }
    return envelope('fixtures/lineups', params, lineups);
  },

  '/fixtures/statistics': (params, nowMs) => {
    const { error, match: m } = fixtureFromParam('fixtures/statistics', params, nowMs);
    if (error) {
      return error;
    }
    let statistics = statisticsJson(m, nowMs);
    if (params.team) {
      statistics = statistics.filter(entry => entry.team.id === int(params.team));
    }
    return envelope('fixtures/statistics', params, statistics);
  },

  '/fixtures/players': (params, nowMs) => {
    const { error, match: m } = fixtureFromParam('fixtures/players', params, nowMs);
    if (error) {
      return error;
    }
    let entries = fixturePlayersJson(m, nowMs);
    if (params.team) {
      entries = entries.filter(entry => entry.team.id === int(params.team));
    }
    return envelope('fixtures/players', params, entries);
  },

  '/players': (params, nowMs) => {
    if (!params.id && !params.team && !params.league && !params.search) {
      return failure('players', params, { required: 'At least one of id, team, league or search is required.' });
    }
    let players;
    let statisticsLeague = null;
    if (params.id) {
      const player = world.playersById.get(int(params.id));
      players = player ? [player] : [];
    } else if (params.team) {
      const team = world.teamsById.get(int(params.team));
      players = team ? team.players : [];
    } else if (params.league) {
      const league = world.leagueById(int(params.league));
      players = league ? league.teams.flatMap(team => team.players) : [];
      statisticsLeague = league;
    } else {
      players = world.allPlayers;
    }
    if (params.search) {
      players = players.filter(
        player => containsIgnoreCase(player.lastname, params.search) || containsIgnoreCase(player.name, params.search)
      );
    }
    const { slice, paging } = paginate(players, params, 20);
    return envelope('players', params, playersWithStatistics(slice, params, nowMs, statisticsLeague), paging);
  },

  '/players/seasons': (params, nowMs) => envelope('players/seasons', params, seasonYears(nowMs)),

  '/players/squads': (params, nowMs) => {
    if (!params.team && !params.player) {
      return failure('players/squads', params, { required: 'At least one of team or player is required.' });
    }
    let team = null;
    if (params.team) {
      team = world.teamsById.get(int(params.team));
    } else {
      const player = world.playersById.get(int(params.player));
      team = player ? player.team : null;
    }
    if (!team) {
      return envelope('players/squads', params, []);
    }
    return envelope('players/squads', params, [
      {
        team: { id: team.id, name: team.name, logo: team.logo },
        players: team.players.map(player => ({
          id: player.id,
          name: player.name,
          age: ageOf(player.birthDate, nowMs),
          number: player.number,
          position: player.position,
          photo: player.photo
        }))
      }
    ]);
  },

  '/players/profiles': (params, nowMs) => {
    let players = world.allPlayers;
    if (params.player) {
      players = players.filter(player => player.id === int(params.player));
    }
    if (params.search) {
      players = players.filter(player => containsIgnoreCase(player.lastname, params.search));
    }
    const { slice, paging } = paginate(players, params, 50);
    return envelope(
      'players/profiles',
      params,
      slice.map(player => ({ player: { ...playerProfileJson(player, nowMs), number: player.number, position: player.position } })),
      paging
    );
  },

  '/players/teams': (params, nowMs) => {
    const guard = requireParams('players/teams', params, ['player']);
    if (guard) {
      return guard;
    }
    const player = world.playersById.get(int(params.player));
    if (!player) {
      return envelope('players/teams', params, []);
    }
    return envelope('players/teams', params, [
      {
        team: { id: player.team.id, name: player.team.name, logo: player.team.logo },
        seasons: [...seasonYears(nowMs)].reverse()
      }
    ]);
  },

  '/players/topscorers': (params, nowMs) => topPlayersRoute('players/topscorers', params, nowMs, 'goals'),
  '/players/topassists': (params, nowMs) => topPlayersRoute('players/topassists', params, nowMs, 'assists'),
  '/players/topyellowcards': (params, nowMs) => topPlayersRoute('players/topyellowcards', params, nowMs, 'yellow'),
  '/players/topredcards': (params, nowMs) => topPlayersRoute('players/topredcards', params, nowMs, 'red'),

  '/predictions': (params, nowMs) => {
    const { error, match: m } = fixtureFromParam('predictions', params, nowMs);
    if (error) {
      return error;
    }
    return envelope('predictions', params, [predictionJson(m, nowMs)]);
  },

  '/coachs': (params, nowMs) => {
    let coaches = world.allCoaches;
    if (params.id) {
      coaches = coaches.filter(coach => coach.id === int(params.id));
    }
    if (params.team) {
      coaches = coaches.filter(coach => coach.team.id === int(params.team));
    }
    if (params.search) {
      coaches = coaches.filter(coach => containsIgnoreCase(coach.lastname, params.search));
    }
    return envelope('coachs', params, coaches.map(coach => coachJson(coach, nowMs)));
  },

  '/transfers': (params, nowMs) => {
    if (!params.player && !params.team) {
      return failure('transfers', params, { required: 'At least one of player or team is required.' });
    }
    let players;
    if (params.player) {
      const player = world.playersById.get(int(params.player));
      players = player ? [player] : [];
    } else {
      const team = world.teamsById.get(int(params.team));
      players = team ? team.players : [];
    }
    const response = players
      .map(player => ({ player, records: transfersFor(player, nowMs) }))
      .filter(entry => entry.records.length > 0)
      .map(entry => ({
        player: { id: entry.player.id, name: entry.player.name },
        update: isoUtc(nowMs),
        transfers: entry.records.map(record => ({
          date: record.date,
          type: record.type,
          teams: {
            in: { id: record.teamIn.id, name: record.teamIn.name, logo: record.teamIn.logo },
            out: { id: record.teamOut.id, name: record.teamOut.name, logo: record.teamOut.logo }
          }
        }))
      }));
    return envelope('transfers', params, response);
  },

  '/trophies': (params, nowMs) => {
    if (!params.player && !params.coach) {
      return failure('trophies', params, { required: 'At least one of player or coach is required.' });
    }
    let team = null;
    if (params.player) {
      team = world.playersById.get(int(params.player))?.team ?? null;
    } else {
      team = world.coachesById.get(int(params.coach))?.team ?? null;
    }
    return envelope('trophies', params, team ? trophiesFor(team, nowMs) : []);
  },

  '/injuries': (params, nowMs) => {
    if (Object.keys(params).length === 0) {
      return failure('injuries', params, { required: 'At least one parameter is required.' });
    }
    let injuries = injuryCandidateMatches(params, nowMs).flatMap(m => injuriesForMatch(m, nowMs));
    if (params.player) {
      injuries = injuries.filter(entry => entry.player.id === int(params.player));
    }
    return envelope('injuries', params, injuries);
  },

  '/sidelined': (params, nowMs) => {
    if (!params.player && !params.coach) {
      return failure('sidelined', params, { required: 'At least one of player or coach is required.' });
    }
    const id = int(params.player ?? params.coach);
    const exists = params.player ? world.playersById.has(id) : world.coachesById.has(id);
    return envelope('sidelined', params, exists ? sidelinedFor(id, nowMs) : []);
  },

  '/odds': (params, nowMs) => {
    if (!params.fixture && !params.league && !params.date) {
      return failure('odds', params, { required: 'At least one of fixture, league or date is required.' });
    }
    let matches;
    if (params.fixture) {
      const parsed = parseFixtureId(int(params.fixture), nowMs);
      matches = parsed ? [match(parsed.league, parsed.w)] : [];
    } else {
      const leagues = params.league
        ? [world.leagueById(int(params.league))].filter(Boolean)
        : world.leagues;
      if (params.date) {
        const range = dayRangeMs(params.date);
        matches = range
          ? leagues
              .flatMap(league => windowsInRange(league, range[0], range[1], nowMs).map(w => match(league, w)))
              .filter(m => matchStatus(m, nowMs).phase === 'pre')
          : [];
      } else {
        matches = upcomingMatches(leagues, nowMs, 3 * 24 * 3600 * 1000);
      }
      if (params.season) {
        matches = matches.filter(m => seasonOf(m.league, m.w) === int(params.season));
      }
    }
    const bookmakerFilter = params.bookmaker ? int(params.bookmaker) : null;
    const betFilter = params.bet ? int(params.bet) : null;
    const { slice, paging } = paginate(matches, params, 10);
    return envelope(
      'odds',
      params,
      slice.map(m => prematchOddsJson(m, nowMs, bookmakerFilter, betFilter)),
      paging
    );
  },

  '/odds/live': (params, nowMs) => {
    let live = liveWindows(nowMs).map(({ league, w }) => match(league, w));
    if (params.fixture) {
      live = live.filter(m => m.id === int(params.fixture));
    }
    if (params.league) {
      live = live.filter(m => m.league.id === int(params.league));
    }
    const betFilter = params.bet ? int(params.bet) : null;
    return envelope('odds/live', params, live.map(m => liveOddsJson(m, nowMs, betFilter)));
  },

  '/odds/live/bets': params => {
    let bets = [
      { id: 36, name: 'Over/Under Line' },
      { id: 59, name: 'Fulltime Result' }
    ];
    if (params.id) {
      bets = bets.filter(bet => bet.id === int(params.id));
    }
    if (params.search) {
      bets = bets.filter(bet => containsIgnoreCase(bet.name, params.search));
    }
    return envelope('odds/live/bets', params, bets);
  },

  '/odds/mapping': (params, nowMs) => {
    const matches = upcomingMatches(world.leagues, nowMs, 7 * 24 * 3600 * 1000);
    const { slice, paging } = paginate(matches, params, 100);
    return envelope(
      'odds/mapping',
      params,
      slice.map(m => {
        const kickoff = kickoffMs(m.league, m.w);
        return {
          league: { id: m.league.id, season: seasonOf(m.league, m.w) },
          fixture: { id: m.id, date: isoUtc(kickoff), timestamp: Math.floor(kickoff / 1000) },
          update: isoUtc(nowMs)
        };
      }),
      paging
    );
  },

  '/odds/bookmakers': params => {
    let bookmakers = BOOKMAKERS;
    if (params.id) {
      bookmakers = bookmakers.filter(bookmaker => bookmaker.id === int(params.id));
    }
    if (params.search) {
      bookmakers = bookmakers.filter(bookmaker => containsIgnoreCase(bookmaker.name, params.search));
    }
    return envelope('odds/bookmakers', params, bookmakers);
  },

  '/odds/bets': params => {
    let bets = BETS;
    if (params.id) {
      bets = bets.filter(bet => bet.id === int(params.id));
    }
    if (params.search) {
      bets = bets.filter(bet => containsIgnoreCase(bet.name, params.search));
    }
    return envelope('odds/bets', params, bets);
  }
};

function topPlayersRoute(get, params, nowMs, metric) {
  const guard = requireParams(get, params, ['league', 'season']);
  if (guard) {
    return guard;
  }
  const league = world.leagueById(int(params.league));
  if (!league || !seasonYears(nowMs).includes(int(params.season))) {
    return envelope(get, params, []);
  }
  return envelope(get, params, rankedPlayers(league, int(params.season), nowMs, metric));
}
