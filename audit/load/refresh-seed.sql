INSERT INTO refresh_tokens (id, user_id, token_hash, issued_at, expires_at)
SELECT gen_random_uuid(), ('a0000000-0000-0000-0000-' || lpad(to_hex(u), 12, '0'))::uuid,
       encode(sha256(convert_to('load-refresh-' || u || '-' || :'run', 'UTF8')), 'hex'), now(), now() + interval '30 days'
FROM generate_series(1, 10000) u;
