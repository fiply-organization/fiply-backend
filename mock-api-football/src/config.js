function env(name, fallback) {
  const value = process.env[name];
  return value === undefined || value === '' ? fallback : value;
}

const cycleMinutes = Math.max(10, Number(env('MOCK_CYCLE_MINUTES', '120')));

export const config = {
  port: Number(env('PORT', '8080')),
  seed: env('MOCK_SEED', '42'),
  cycleMinutes,
  matchScale: cycleMinutes / 120,
  requireApiKey: env('MOCK_REQUIRE_KEY', 'true') === 'true',
  dailyLimit: Number(env('MOCK_DAILY_LIMIT', '75000'))
};
