import { pick, pickInt, rngFor } from './rng.js';

const MEDIA = 'https://media.mock-football.local';
const PICTURES = 'https://api.dicebear.com/9.x';

function picture(style, seed, extra = '') {
  return `${PICTURES}/${style}/png?seed=${seed}&size=128${extra}`;
}

const FIRST_NAMES = [
  'Adam', 'Boris', 'Casper', 'Damian', 'Emil', 'Felix', 'Gustav', 'Hugo', 'Igor', 'Jonas',
  'Karl', 'Leon', 'Marek', 'Nikola', 'Oskar', 'Pavel', 'Rafael', 'Stefan', 'Tomas', 'Viktor',
  'Anton', 'Bruno', 'Dario', 'Erik', 'Filip', 'Georg', 'Henrik', 'Ivan', 'Jakub', 'Kamil',
  'Lukas', 'Milan', 'Noel', 'Otto', 'Patrik', 'Roman', 'Simon', 'Teodor', 'Urban', 'Zoran'
];

const LAST_NAMES = [
  'Novak', 'Kovac', 'Horvat', 'Petrov', 'Ivanov', 'Sokolov', 'Weiss', 'Schmidt', 'Keller', 'Wagner',
  'Berg', 'Holm', 'Lund', 'Dahl', 'Storm', 'Falk', 'Vinter', 'Bjorn', 'Kraft', 'Stein',
  'Wolf', 'Fuchs', 'Adler', 'Brandt', 'Ritter', 'Sturm', 'Vogel', 'Frost', 'Hansen', 'Olsen',
  'Larsen', 'Nilsen', 'Berger', 'Koch', 'Mayer', 'Lang', 'Gruber', 'Huber', 'Baumann', 'Winkler',
  'Moser', 'Egger', 'Steiner', 'Brunner', 'Fischer', 'Weber', 'Krause', 'Roth'
];

const REFEREES = ['A. Sharp', 'B. Stone', 'C. Field', 'D. Marsh', 'E. Brook', 'F. Hill', 'G. Lake', 'H. Wood'];

const FORMATIONS = ['4-3-3', '4-4-2', '4-2-3-1', '3-4-3'];

const COLOR_PALETTE = ['e63946', '457b9d', '2a9d8f', 'f4a261', '9b5de5', '00b4d8', 'ef476f', '06d6a0', '118ab2', 'ffd166'];

const VENUE_SUFFIXES = ['Arena', 'Stadium', 'Park'];

const COUNTRIES = [
  { name: 'Testland', code: 'TL', flag: `${MEDIA}/flags/tl.svg` },
  { name: 'Mockovia', code: 'MK', flag: `${MEDIA}/flags/mk.svg` }
];

const WORLD = { name: 'World', code: null, flag: null };

const TOURNAMENT_SEEDS = [
  {
    id: 1003,
    ordinal: 3,
    name: 'Mock Cup',
    kind: 'cup',
    participants: [1103, 1104, 1105, 1106, 1107, 1108, 1109, 1110, 1203, 1204, 1205, 1206, 1207, 1208, 1209, 1210]
  },
  {
    id: 1004,
    ordinal: 4,
    name: 'Mock Champions League',
    kind: 'leaguePhase',
    participants: [1101, 1102, 1103, 1104, 1105, 1106, 1107, 1108, 1201, 1202, 1203, 1204, 1205, 1206, 1207, 1208]
  }
];

const LEAGUE_SEEDS = [
  {
    id: 1001,
    ordinal: 1,
    name: 'Testland Super League',
    country: COUNTRIES[0],
    teamBase: 1100,
    teams: [
      ['Alpha United', 'ALP', 'Alphaville'],
      ['Bravo City', 'BRA', 'Bravopolis'],
      ['Crimson Rovers', 'CRI', 'Redfield'],
      ['Delta Athletic', 'DEL', 'Deltaburg'],
      ['Echo Rangers', 'ECH', 'Echo Bay'],
      ['Foxtrot Town', 'FOX', 'Foxfield'],
      ['Granite FC', 'GRA', 'Granite Hills'],
      ['Harbor Wanderers', 'HAR', 'Port Harbor'],
      ['Iron Valley', 'IRO', 'Ironton'],
      ['Jade Dynamo', 'JAD', 'Jadeford']
    ]
  },
  {
    id: 1002,
    ordinal: 2,
    name: 'Mockovia Premier Division',
    country: COUNTRIES[1],
    teamBase: 1200,
    teams: [
      ['Kestrel FC', 'KES', 'Kestrel City'],
      ['Lumen Sporting', 'LUM', 'Lumengrad'],
      ['Meteor Star', 'MET', 'Meteorsk'],
      ['Nordia Warriors', 'NOR', 'Nordia'],
      ['Obsidian Club', 'OBS', 'Obsidianov'],
      ['Polaris United', 'POL', 'Polarisk'],
      ['Quartz Miners', 'QUA', 'Quartzberg'],
      ['Raven Rovers', 'RAV', 'Ravengrad'],
      ['Solar Dynamo', 'SOL', 'Solargrad'],
      ['Tundra Wolves', 'TUN', 'Tundravik']
    ]
  }
];

const SQUAD_GROUPS = [
  ['Goalkeeper', 2],
  ['Defender', 7],
  ['Midfielder', 8],
  ['Attacker', 5]
];

const POSITION_LETTER = { Goalkeeper: 'G', Defender: 'D', Midfielder: 'M', Attacker: 'F' };

function personName(rng) {
  const firstname = pick(rng, FIRST_NAMES);
  const lastname = pick(rng, LAST_NAMES);
  return { firstname, lastname, name: `${firstname.charAt(0)}. ${lastname}` };
}

function buildPlayer(team, slot, group) {
  const id = team.id * 100 + slot;
  const rng = rngFor('player', id);
  const { firstname, lastname, name } = personName(rng);
  const birthYear = pickInt(rng, 1988, 2006);
  const birthMonth = pickInt(rng, 1, 12);
  const birthDay = pickInt(rng, 1, 28);
  const domestic = rng() < 0.85;
  return {
    id,
    slot,
    teamId: team.id,
    name,
    firstname,
    lastname,
    number: slot,
    position: group,
    positionLetter: POSITION_LETTER[group],
    birthDate: `${birthYear}-${String(birthMonth).padStart(2, '0')}-${String(birthDay).padStart(2, '0')}`,
    birthPlace: domestic ? team.city : 'Farland',
    birthCountry: domestic ? team.country.name : 'Farland',
    nationality: domestic ? team.country.name : 'Farland',
    height: `${pickInt(rng, 168, 198)} cm`,
    weight: `${pickInt(rng, 62, 92)} kg`,
    photo: picture('personas', `player-${id}`)
  };
}

function buildSquad(team) {
  const players = [];
  let slot = 1;
  for (const [group, count] of SQUAD_GROUPS) {
    for (let i = 0; i < count; i++) {
      players.push(buildPlayer(team, slot, group));
      slot++;
    }
  }
  return players;
}

function buildLineup(team) {
  const rows = team.formation.split('-').map(Number);
  const defenders = team.players.slice(2, 2 + rows[0]);
  const middleRows = rows.slice(1, -1);
  const attackers = team.players.slice(17, 17 + rows[rows.length - 1]);
  const starters = [{ player: team.players[0], grid: '1:1' }];
  defenders.forEach((player, i) => starters.push({ player, grid: `2:${i + 1}` }));
  let midIndex = 9;
  middleRows.forEach((count, rowIdx) => {
    for (let i = 0; i < count; i++) {
      starters.push({ player: team.players[midIndex], grid: `${3 + rowIdx}:${i + 1}` });
      midIndex++;
    }
  });
  const lastRow = 3 + middleRows.length;
  attackers.forEach((player, i) => starters.push({ player, grid: `${lastRow}:${i + 1}` }));
  const starterIds = new Set(starters.map(entry => entry.player.id));
  const bench = team.players.filter(player => !starterIds.has(player.id)).slice(0, 7);
  return { starters, bench };
}

function buildCoach(team) {
  const id = team.id * 100 + 99;
  const rng = rngFor('coach', id);
  const { firstname, lastname, name } = personName(rng);
  const birthYear = pickInt(rng, 1958, 1980);
  return {
    id,
    name,
    firstname,
    lastname,
    birthDate: `${birthYear}-${String(pickInt(rng, 1, 12)).padStart(2, '0')}-${String(pickInt(rng, 1, 28)).padStart(2, '0')}`,
    birthPlace: team.city,
    birthCountry: team.country.name,
    nationality: team.country.name,
    height: `${pickInt(rng, 172, 194)} cm`,
    weight: `${pickInt(rng, 70, 95)} kg`,
    photo: picture('personas', `coach-${id}`)
  };
}

function buildTeam(leagueSeed, index) {
  const [name, code, city] = leagueSeed.teams[index];
  const id = leagueSeed.teamBase + index + 1;
  const rng = rngFor('team', id);
  const team = {
    id,
    name,
    code,
    city,
    country: leagueSeed.country,
    leagueId: leagueSeed.id,
    founded: pickInt(rng, 1890, 1995),
    national: false,
    strength: 0.75 + rng() * 0.6,
    formation: pick(rng, FORMATIONS),
    colorPrimary: pick(rng, COLOR_PALETTE),
    venue: {
      id: id + 800,
      name: `${city} ${pick(rng, VENUE_SUFFIXES)}`,
      address: `${pickInt(rng, 1, 200)} Main Street`,
      city,
      country: leagueSeed.country.name,
      capacity: pickInt(rng, 12, 65) * 1000,
      surface: 'grass',
      image: `${MEDIA}/venues/${id + 800}.png`
    }
  };
  team.logo = picture('shapes', `team-${id}`, `&backgroundColor=${team.colorPrimary}`);
  team.players = buildSquad(team);
  team.coach = buildCoach(team);
  const { starters, bench } = buildLineup(team);
  team.starters = starters;
  team.bench = bench;
  return team;
}

function buildLeague(seed) {
  const league = {
    id: seed.id,
    ordinal: seed.ordinal,
    name: seed.name,
    type: 'League',
    kind: 'league',
    logo: picture('rings', `league-${seed.id}`),
    country: seed.country
  };
  league.teams = seed.teams.map((entry, index) => buildTeam(seed, index));
  league.teams.forEach(team => {
    team.league = league;
    team.competitions = [league];
  });
  return league;
}

const domesticLeagues = LEAGUE_SEEDS.map(buildLeague);
const teamsById = new Map();
const playersById = new Map();
const coachesById = new Map();

for (const league of domesticLeagues) {
  for (const team of league.teams) {
    teamsById.set(team.id, team);
    coachesById.set(team.coach.id, team.coach);
    team.coach.team = team;
    for (const player of team.players) {
      player.team = team;
      playersById.set(player.id, player);
    }
  }
}

function buildTournament(seed) {
  const tournament = {
    id: seed.id,
    ordinal: seed.ordinal,
    name: seed.name,
    type: 'Cup',
    kind: seed.kind,
    logo: picture('rings', `league-${seed.id}`),
    country: WORLD,
    teams: seed.participants.map(id => teamsById.get(id))
  };
  tournament.teams.forEach(team => team.competitions.push(tournament));
  return tournament;
}

const leagues = [...domesticLeagues, ...TOURNAMENT_SEEDS.map(buildTournament)];

export const world = {
  media: MEDIA,
  countries: [...COUNTRIES, WORLD],
  leagues,
  referees: REFEREES,
  teamsById,
  playersById,
  coachesById,
  allTeams: domesticLeagues.flatMap(league => league.teams),
  allPlayers: [...playersById.values()],
  allCoaches: [...coachesById.values()],
  leagueById(id) {
    return leagues.find(league => league.id === id) ?? null;
  },
  leagueByOrdinal(ordinal) {
    return leagues.find(league => league.ordinal === ordinal) ?? null;
  }
};

export function ageOf(birthDate, nowMs) {
  return Math.floor((nowMs - Date.parse(birthDate)) / (365.25 * 24 * 3600 * 1000));
}

export function transfersFor(player, nowMs) {
  const rng = rngFor('transfers', player.id);
  const count = pickInt(rng, 0, 3);
  if (count === 0) {
    return [];
  }
  const year = new Date(nowMs).getUTCFullYear();
  const others = world.allTeams.filter(team => team.id !== player.teamId);
  const chain = [player.team];
  for (let i = 0; i < count; i++) {
    chain.push(pick(rng, others));
  }
  const types = ['Free', 'Loan', 'N/A', '€ 1.2M', '€ 4.5M', '€ 850K'];
  const records = [];
  for (let i = 0; i < count; i++) {
    const month = i % 2 === 0 ? '07' : '01';
    records.push({
      date: `${year - i - 1}-${month}-01`,
      type: pick(rng, types),
      teamIn: chain[i],
      teamOut: chain[i + 1]
    });
  }
  return records;
}

export function sidelinedFor(id, nowMs) {
  const rng = rngFor('sidelined', id);
  const count = pickInt(rng, 0, 3);
  const year = new Date(nowMs).getUTCFullYear();
  const types = ['Muscle Injury', 'Knee Injury', 'Ankle Injury', 'Illness', 'Suspended'];
  const entries = [];
  for (let i = 0; i < count; i++) {
    const startMonth = pickInt(rng, 1, 11);
    const startDay = pickInt(rng, 1, 27);
    const lengthDays = pickInt(rng, 5, 30);
    const start = new Date(Date.UTC(year - 1 - i, startMonth - 1, startDay));
    const end = new Date(start.getTime() + lengthDays * 24 * 3600 * 1000);
    entries.push({
      type: pick(rng, types),
      start: start.toISOString().slice(0, 10),
      end: end.toISOString().slice(0, 10)
    });
  }
  return entries;
}
