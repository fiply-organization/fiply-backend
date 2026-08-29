import { test } from 'node:test';
import assert from 'node:assert/strict';
import { lruGet, lruSet } from '../src/lru.js';

test('a hit survives eviction while an untouched entry does not', () => {
  const cache = new Map();
  lruSet(cache, 'a', 1, 2);
  lruSet(cache, 'b', 2, 2);

  lruGet(cache, 'a');
  lruSet(cache, 'c', 3, 2);

  assert.equal(lruGet(cache, 'a'), 1, 'a was read, so it is the newest');
  assert.equal(lruGet(cache, 'b'), undefined, 'b was the least recently used');
  assert.equal(lruGet(cache, 'c'), 3);
});

test('crossing the limit drops one entry, not the whole cache', () => {
  const cache = new Map();
  for (let i = 0; i < 50; i++) {
    lruSet(cache, i, i, 10);
  }

  assert.equal(cache.size, 10, 'the cache stays full instead of emptying itself');
  assert.equal(lruGet(cache, 49), 49, 'the newest entry is there');
  assert.equal(lruGet(cache, 0), undefined, 'the oldest is gone');
});

test('overwriting a key does not grow the cache or lose its place', () => {
  const cache = new Map();
  lruSet(cache, 'a', 1, 2);
  lruSet(cache, 'b', 2, 2);
  lruSet(cache, 'a', 11, 2);
  lruSet(cache, 'c', 3, 2);

  assert.equal(cache.size, 2);
  assert.equal(lruGet(cache, 'a'), 11, 'rewritten and therefore newest');
  assert.equal(lruGet(cache, 'b'), undefined);
});

test('a limit of zero keeps nothing rather than looping forever', () => {
  const cache = new Map();
  lruSet(cache, 'a', 1, 0);

  assert.equal(cache.size, 0);
});
