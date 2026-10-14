INSERT INTO device_tokens (user_id, token, platform, created_at, last_seen_at)
SELECT ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid,
       'load-device-' || u, CASE WHEN u % 2 = 0 THEN 'ANDROID' ELSE 'IOS' END, now(), now()
FROM generate_series(1, 10000) u
ON CONFLICT DO NOTHING;

ANALYZE device_tokens;
