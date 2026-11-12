INSERT INTO users (id, login, email, role, status, points, created_at, updated_at)
VALUES ('b1e00000-0000-0000-0000-000000000001', 'invites1', 'invites1@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('b1e00000-0000-0000-0000-000000000002', 'invites2', 'invites2@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('b1e00000-0000-0000-0000-000000000003', 'invites3', 'invites3@example.com', 'USER', 'ACTIVE', 0, now(), now()),
       ('b1e00000-0000-0000-0000-000000000004', 'invites4', 'invites4@example.com', 'USER', 'ACTIVE', 0, now(), now())
ON CONFLICT (id) DO NOTHING;

INSERT INTO users (id, login, login_generated, email, role, status, points, created_at, updated_at)
VALUES ('b1e00000-0000-0000-0000-000000000099', 'jan.kowalski', TRUE, 'invites99@example.com', 'USER', 'ACTIVE', 0,
        now(), now())
ON CONFLICT (id) DO NOTHING;
