import { test } from 'node:test';
import assert from 'node:assert/strict';
import { routes } from '../src/handlers.js';

const now = Date.now();

for (const path of ['/fixtures', '/leagues']) {
  test(`${path} rejects the page parameter with HTTP 200 errors, like the real provider`, () => {
    const body = routes[path]({ league: '1001', page: '1' }, now, { requestsToday: 0 });

    assert.deepEqual(body.errors, { page: 'The Page field do not exist.' });
    assert.deepEqual(body.response, []);
  });
}

test('/fixtures without page answers normally', () => {
  const season = String(new Date(now).getUTCFullYear());
  const body = routes['/fixtures']({ league: '1001', season }, now, { requestsToday: 0 });

  assert.deepEqual(body.errors, []);
  assert.ok(body.response.length > 0);
});

test('/players still paginates, because the real /players does', () => {
  const season = String(new Date(now).getUTCFullYear());
  const body = routes['/players']({ league: '1001', season, page: '2' }, now, { requestsToday: 0 });

  assert.deepEqual(body.errors, []);
  assert.equal(body.paging.current, 2);
});
