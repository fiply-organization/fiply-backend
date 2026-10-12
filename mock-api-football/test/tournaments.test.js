import test from 'node:test';
import assert from 'node:assert/strict';
import { routes } from '../src/handlers.js';

const YEAR = 2026;
const at = (month, day, hour = 12) => Date.UTC(YEAR, month, day, hour);
const fixtures = (params, nowMs) => routes['/fixtures'](params, nowMs).response;

test('the cup plays its bracket through to one winner, each round fed by the winners of the one before', () => {
  const games = fixtures({ league: '1003', season: String(YEAR) }, at(11, 31, 23));
  const rounds = [...new Set(games.map(game => game.league.round))];
  assert.deepEqual(rounds, ['Round of 16', 'Quarter-finals', 'Semi-finals', 'Final']);
  assert.equal(games.length, 15);
  const winners = new Set(games
    .filter(game => game.league.round === 'Quarter-finals')
    .flatMap(game => [game.teams.home, game.teams.away].filter(team => team.winner).map(team => team.id)));
  for (const semi of games.filter(game => game.league.round === 'Semi-finals')) {
    assert.ok(winners.has(semi.teams.home.id) && winners.has(semi.teams.away.id));
  }
  for (const game of games) {
    assert.ok(game.teams.home.winner !== game.teams.away.winner, 'a knockout match always has a winner');
    assert.ok(['FT', 'AET', 'PEN'].includes(game.fixture.status.short));
  }
});

test('a later round is not published before the round feeding it is over', () => {
  const games = fixtures({ league: '1003', season: String(YEAR) }, at(2, 19));
  assert.ok(games.some(game => game.fixture.status.short === 'NS'), 'the round of 16 is still being played');
  assert.ok(games.every(game => game.league.round === 'Round of 16'));
});

test('the league phase has a table with its bands and a bracket that starts from it', () => {
  const nowMs = at(11, 31, 23);
  const table = routes['/standings']({ league: '1004', season: String(YEAR) }, nowMs).response[0].league.standings[0];
  assert.equal(table.length, 16);
  assert.ok(table.every(row => row.all.played === 4));
  assert.match(table[0].description, /Knockout Stage/);
  assert.match(table[4].description, /Play-offs/);
  assert.equal(table[15].description, null);
  const playoffs = fixtures({ league: '1004', season: String(YEAR), round: 'Knockout Round Play-offs' }, nowMs);
  assert.deepEqual(playoffs.map(game => game.teams.home.id), table.slice(4, 8).map(row => row.team.id));
  assert.equal(routes['/standings']({ league: '1003', season: String(YEAR) }, nowMs).response.length, 0);
});

test('a drawn knockout match goes through every pause of extra time and ends on penalties or after it', () => {
  const nowMs = at(11, 31, 23);
  const decided = [1003, 1004].flatMap(league => fixtures({ league: String(league), season: String(YEAR) }, nowMs))
    .filter(game => game.score.extratime.home !== null);
  assert.ok(decided.length > 0, 'the seed should send at least one tie to extra time');
  for (const game of decided) {
    assert.equal(game.score.fulltime.home, game.score.fulltime.away);
    assert.equal(game.fixture.status.short, game.score.penalty.home === null ? 'AET' : 'PEN');
  }
  const game = decided[0];
  const kickoff = game.fixture.timestamp * 1000;
  const minute = 60000;
  const short = offset => fixtures({ id: String(game.fixture.id) }, kickoff + offset * minute)[0].fixture.status;
  assert.deepEqual([short(107).short, short(107).elapsed], ['BT', 90]);
  assert.equal(short(115).short, 'ET');
  assert.deepEqual([short(126).short, short(126).elapsed], ['BT', 105]);
});
