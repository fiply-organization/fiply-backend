import { test } from 'node:test';
import assert from 'node:assert/strict';
import { match } from '../src/simulation.js';
import { seasonOf } from '../src/schedule.js';
import { world } from '../src/world.js';

const league = world.leagues[0];

function windowInYear(year) {
  let w = 0;
  while (seasonOf(league, w) < year) {
    w += 1;
  }
  return w;
}

test('the same match comes back as the same object, so the world stays a function of seed and time', () => {
  const w = windowInYear(new Date().getUTCFullYear());

  assert.equal(match(league, w), match(league, w), 'a second read is served from the cache');
});

test('matches of different seasons are cached side by side', () => {
  const thisYear = new Date().getUTCFullYear();
  const current = windowInYear(thisYear);
  const previous = windowInYear(thisYear - 1);

  const currentMatch = match(league, current);
  const previousMatch = match(league, previous);

  assert.equal(seasonOf(league, current), thisYear);
  assert.equal(seasonOf(league, previous), thisYear - 1);
  assert.equal(match(league, current), currentMatch, 'reading the older season did not evict the newer one');
  assert.equal(match(league, previous), previousMatch);
});
