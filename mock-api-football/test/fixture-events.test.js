import { test } from 'node:test';
import assert from 'node:assert/strict';
import { routes } from '../src/handlers.js';

const now = Date.now();
const fixtures = params => routes['/fixtures'](params, now).response;

test('a fixture asked for by id carries its events, as the real API does', () => {
  const [first] = fixtures({ league: '1001', season: String(new Date().getUTCFullYear()) });
  assert.ok(first, 'the league has fixtures this season');

  const [byId] = fixtures({ id: String(first.fixture.id) });
  const [byIds] = fixtures({ ids: String(first.fixture.id) });

  assert.ok(Array.isArray(byId.events));
  assert.ok(Array.isArray(byIds.events));
  assert.deepEqual(byIds.events, routes['/fixtures/events']({ fixture: String(first.fixture.id) }, now).response);
});

test('a fixture list by league leaves events out, as the real API does', () => {
  const [first] = fixtures({ league: '1001', season: String(new Date().getUTCFullYear()) });

  assert.equal(first.events, undefined);
});

test('a fixture asked for by ids carries its line-ups and statistics, as the real API does', () => {
  const [first] = fixtures({ league: '1001', season: String(new Date().getUTCFullYear()) });
  const id = String(first.fixture.id);

  const [byIds] = fixtures({ ids: id });

  assert.deepEqual(byIds.lineups, routes['/fixtures/lineups']({ fixture: id }, now).response);
  assert.deepEqual(byIds.statistics, routes['/fixtures/statistics']({ fixture: id }, now).response);
});

test('a fixture list by league leaves line-ups and statistics out, as the real API does', () => {
  const [first] = fixtures({ league: '1001', season: String(new Date().getUTCFullYear()) });

  assert.equal(first.lineups, undefined);
  assert.equal(first.statistics, undefined);
});
