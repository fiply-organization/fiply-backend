INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('a7e00000-0000-0000-0000-000000000001', 'rankplayer',   'rankplayer@example.com',   'USER', 'ACTIVE', 0, now(), now()),
       ('a7e00000-0000-0000-0000-000000000002', 'rankmate',     'rankmate@example.com',     'USER', 'ACTIVE', 0, now(), now()),
       ('a7e00000-0000-0000-0000-000000000003', 'rankstranger', 'rankstranger@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('a7e00000-0000-0000-0000-000000000004', 'rankrookie',   'rankrookie@example.com',   'USER', 'ACTIVE', 0, now(), now()),
       ('a7e00000-0000-0000-0000-000000000005', 'ranknewbie',   'ranknewbie@example.com',   'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO groups (id, name, invite_code, created_at)
VALUES ('a7a00000-0000-0000-0000-000000000001', 'Rank Group', 'SEEDRNK7', now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO group_members (group_id, user_id, role, joined_at)
VALUES ('a7a00000-0000-0000-0000-000000000001', 'a7e00000-0000-0000-0000-000000000001', 'OWNER', now()),
       ('a7a00000-0000-0000-0000-000000000001', 'a7e00000-0000-0000-0000-000000000002', 'MEMBER', now())
ON CONFLICT DO NOTHING;
