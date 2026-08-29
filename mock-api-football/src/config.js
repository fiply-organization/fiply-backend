function env(name, fallback) {
  const value = process.env[name];
  return value === undefined || value === '' ? fallback : value;
}

function numberEnv(name, fallback, minimum) {
  const raw = env(name, fallback);
  const parsed = Number(raw);
  if (!Number.isFinite(parsed)) {
    console.warn(`${name}="${raw}" is not a number, falling back to ${fallback}`);
    return bounded(Number(fallback), minimum);
  }
  return bounded(parsed, minimum);
}

function bounded(value, minimum) {
  return minimum === undefined ? value : Math.max(minimum, value);
}

const cycleMinutes = numberEnv('MOCK_CYCLE_MINUTES', '120', 10);

export const config = {
  port: numberEnv('PORT', '8080', 1),
  seed: env('MOCK_SEED', '42'),
  cycleMinutes,
  matchScale: cycleMinutes / 120,
  requireApiKey: env('MOCK_REQUIRE_KEY', 'true') === 'true',
  chaos: env('MOCK_CHAOS', 'false') === 'true',
  dailyLimit: numberEnv('MOCK_DAILY_LIMIT', '75000', 1),
  minuteLimit: numberEnv('MOCK_MINUTE_LIMIT', '450', 1)
};
