# Pomiar hot pathów

Seed: 24349 ms. Wiersze: 800490 user_predictions, 3800 fixtures, 10000 users, 12000 player_statistics.

| endpoint | status | statements | entities loaded | collections fetched | median ms (3 ciepłe) | najwolniejsze zapytanie (ms, auto_explain) |
|---|---:|---:|---:|---:|---:|---|
| GET /api/competitions/counts | 200 | 2 | 52 | 0 | 30.2 | 0.38: Sort → Sort Key: l1_0.api_id, f1_0.kickoff_at, f1_0.api_id → Sort Method: quicksort  Memory: 28kB → Hash Join |
| GET /api/me/fixtures/days | 200 | 3 | 720 | 0 | 44.7 | 4.18: Sort → Sort Key: l1_0.api_id, f1_0.kickoff_at, f1_0.api_id → Sort Method: quicksort  Memory: 196kB → Hash Join |
| GET /api/competitions/{id}/fixtures | 200 | 2 | 52 | 0 | 20.0 | 0.23: Sort → Sort Key: f1_0.kickoff_at, f1_0.api_id → Sort Method: quicksort  Memory: 28kB → Nested Loop |
| GET /api/me/predictions | 200 | 4 | 82 | 0 | 24.5 | 0.62: Hash Join → Hash Cond: (s1_0.league_id = l1_0.id) → Hash Join → Hash Cond: (f1_0.season_id = s1_0.id) |
| GET /api/me/predictions?started=true | 200 | 4 | 82 | 0 | 48.0 | 1.31: Hash Join → Hash Cond: (s1_0.league_id = l1_0.id) → Hash Join → Hash Cond: (f1_0.season_id = s1_0.id) |
| GET /api/me/season-markets | 200 | 14 | 20 | 0 | 32.0 | 0.31: GroupAggregate → Sort → Sort Key: season_id, group_label → Sort Method: quicksort  Memory: 36kB |
| GET /api/competitions/{id}/season-markets | 200 | 7 | 2 | 0 | 19.5 | 0.09: GroupAggregate → Sort → Sort Key: group_label → Sort Method: quicksort  Memory: 26kB |
| GET /api/me/stats | 200 | 2 | 0 | 0 | 11.4 | 1.10: Aggregate → HashAggregate → Subquery Scan on runs → WindowAgg |
| GET /api/me/stats/competitions | 200 | 7 | 20 | 0 | 36.4 | 5.32: Unique → Sort → Sort Key: season_id → Sort Method: quicksort  Memory: 25kB |
| GET /api/fixtures/{id} | 200 | 1 | 5 | 0 | 9.4 | 0.27: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| GET /api/fixtures/{id}/players | 200 | 6 | 130 | 0 | 31.2 | 0.76: Hash Join → Hash Cond: (ps1_0.player_id = p1_0.id) → Bitmap Heap Scan on player_statistics ps1_0 → Bitmap Index Scan on idx_player_statistics_season_clean_sheets |
| GET /api/fixtures/{id}/lineups | 200 | 7 | 125 | 0 | 26.8 | 0.74: Hash Join → Hash Cond: (ps1_0.player_id = p1_0.id) → Bitmap Heap Scan on player_statistics ps1_0 → Bitmap Index Scan on idx_player_statistics_season_clean_sheets |
| GET /api/fixtures/{id}/stats | 200 | 2 | 5 | 0 | 13.4 | 0.36: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| GET /api/fixtures/{id}/form | 200 | 8 | 26 | 0 | 31.1 | 2.30: Limit → Sort → Sort Key: f1_0.kickoff_at DESC → Sort Method: top-N heapsort  Memory: 30kB |
| GET /api/fixtures/{id}/events | 200 | 3 | 16 | 0 | 11.2 | 0.59: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| GET /api/fixtures/{id}/my-prediction | 200 | 3 | 8 | 0 | 13.8 | 0.58: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| GET /api/fixtures/{id}/predictions/distribution | 200 | 8 | 13 | 0 | 22.9 | 2.14: Sort → Sort Key: (count(id)) DESC, predicted_home_goals, predicted_away_goals → Sort Method: quicksort  Memory: 25kB → GroupAggregate |
| GET /api/fixtures/{id}/ranking | 200 | 7 | 23 | 0 | 21.1 | 1.06: Unique → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY ('{a0000000-0000-0000-0000-000000000010,a0000000-0000-0000-0000-000000000222,a0000000-0000-0000-0000-000000000204,a0000000-0000-0000-0000-000000000218,a0000000-0000-0000-0000-0000000001fa,a0000000-0000-0000-0000-00000000020e}'::uuid[])) |
| GET /api/fixtures/{id}/prediction/result | 200 | 2 | 7 | 0 | 8.4 | 0.20: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| PUT /api/fixtures/{id}/prediction | 200 | 3 | 8 | 0 | 9.6 | 0.26: Nested Loop → Nested Loop → Hash Join → Hash Cond: (at1_0.id = f1_0.away_team_id) |
| GET /api/competitions/{id}/standings | 200 | 1 | 40 | 0 | 8.9 | 0.25: Sort → Sort Key: s1_0.group_label NULLS FIRST, s1_0.rank → Sort Method: quicksort  Memory: 28kB → Nested Loop |
| GET /api/competitions/{id}/leaders | 200 | 5 | 40 | 0 | 25.8 | 2.05: Limit → Sort → Sort Key: (sum(ps1_0.goals)) DESC, (sum(ps1_0.minutes)) → Sort Method: top-N heapsort  Memory: 25kB |
| GET /api/competitions/{id}/players?search=pl | 200 | 5 | 122 | 0 | 28.9 | 2.65: Limit → Sort → Sort Key: (CASE WHEN ((prev.goals IS NULL) AND (prev.assists IS NULL)) THEN NULL::bigint ELSE (COALESCE(prev.goals, '0'::bigint) + COALESCE(prev.assists, '0'::bigint)) END) DESC NULLS LAST, ((sum(COALESCE(s.goals, 0)) + sum(COALESCE(s.assists, 0)))) DESC, p.name → Sort Method: top-N heapsort  Memory: 36kB |
| GET /api/sports/football/competitions | 200 | 5 | 20 | 0 | 24.0 | 3.82: HashAggregate → Seq Scan on fixtures f1_0 |
| GET /api/leaderboard (global) | 200 | 2 | 20 | 0 | 44.8 | 0.79: GroupAggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY ('{a0000000-0000-0000-0000-000000000010,a0000000-0000-0000-0000-000000002710,a0000000-0000-0000-0000-00000000270f,a0000000-0000-0000-0000-00000000270e,a0000000-0000-0000-0000-00000000270d,a0000000-0000-0000-0000-00000000270c,a0000000-0000-0000-0000-00000000270b,a0000000-0000-0000-0000-00000000270a,a0000000-0000-0000-0000-000000002709,a0000000-0000-0000-0000-000000002708,a0000000-0000-0000-0000-000000002707,a0000000-0000-0000-0000-000000002706,a0000000-0000-0000-0000-000000002705,a0000000-0000-0000-0000-000000002704,a0000000-0000-0000-0000-000000002703,a0000000-0000-0000-0000-000000002702,a0000000-0000-0000-0000-000000002701,a0000000-0000-0000-0000-000000002700,a0000000-0000-0000-0000-0000000026ff,a0000000-0000-0000-0000-0000000026fe}'::uuid[])) |
| GET /api/leaderboard?around=ME | 200 | 2 | 20 | 0 | 46.5 | 1.38: GroupAggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY ('{a0000000-0000-0000-0000-000000000010,a0000000-0000-0000-0000-000000002710,a0000000-0000-0000-0000-00000000270f,a0000000-0000-0000-0000-00000000270e,a0000000-0000-0000-0000-00000000270d,a0000000-0000-0000-0000-00000000270c,a0000000-0000-0000-0000-00000000270b,a0000000-0000-0000-0000-00000000270a,a0000000-0000-0000-0000-000000002709,a0000000-0000-0000-0000-000000002708,a0000000-0000-0000-0000-000000002707,a0000000-0000-0000-0000-000000002706,a0000000-0000-0000-0000-000000002705,a0000000-0000-0000-0000-000000002704,a0000000-0000-0000-0000-000000002703,a0000000-0000-0000-0000-000000002702,a0000000-0000-0000-0000-000000002701,a0000000-0000-0000-0000-000000002700,a0000000-0000-0000-0000-0000000026ff,a0000000-0000-0000-0000-0000000026fe}'::uuid[])) |
| GET /api/leaderboard?scope=FRIENDS | 200 | 3 | 21 | 0 | 17.9 | 1.07: GroupAggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY ('{a0000000-0000-0000-0000-000000000010,a0000000-0000-0000-0000-000000000011,a0000000-0000-0000-0000-000000000012,a0000000-0000-0000-0000-000000000013,a0000000-0000-0000-0000-000000000014,a0000000-0000-0000-0000-000000000015,a0000000-0000-0000-0000-00000000000b,a0000000-0000-0000-0000-00000000000c,a0000000-0000-0000-0000-00000000000d,a0000000-0000-0000-0000-00000000000e,a0000000-0000-0000-0000-00000000000f}'::uuid[])) |
| GET /api/leaderboard?groupId= | 200 | 6 | 5 | 0 | 24.4 | 0.92: GroupAggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY ('{a0000000-0000-0000-0000-000000000010,a0000000-0000-0000-0000-000000000011,a0000000-0000-0000-0000-000000000012,a0000000-0000-0000-0000-000000000013,a0000000-0000-0000-0000-000000000014}'::uuid[])) |
| GET /api/leaderboard/ladder | 200 | 5 | 20 | 0 | 158.2 | 79.03: Subquery Scan on p → WindowAgg → Sort → Sort Key: latest.tier_index DESC, (CASE WHEN (latest.tier_index >= 0) THEN floor(latest.bar) ELSE (latest.settled_count)::double precision END) DESC, latest.accuracy DESC NULLS LAST, latest.user_id |
| GET /api/leaderboard/ladder?around=ME | 200 | 5 | 20 | 0 | 154.9 | 84.15: Subquery Scan on p → WindowAgg → Sort → Sort Key: latest.tier_index DESC, (CASE WHEN (latest.tier_index >= 0) THEN floor(latest.bar) ELSE (latest.settled_count)::double precision END) DESC, latest.accuracy DESC NULLS LAST, latest.user_id |
| GET /api/me/groups | 200 | 16 | 44 | 0 | 46.7 | 0.84: GroupAggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = ANY (ARRAY[$1, $2, $3, $4, $5, $6])) |
| GET /api/groups/{id} | 200 | 8 | 12 | 0 | 15.3 | 1.57: Index Scan using pk_groups on groups g1_0 → Index Cond: (id = 'b0000000-0000-0000-0000-000000000003'::uuid) |
| GET /api/me/rank | 200 | 3 | 1 | 0 | 12.5 | 1.10: Sort → Sort Key: settled_at, id → Sort Method: quicksort  Memory: 63kB → Index Scan using idx_user_predictions_user on user_predictions up1_0 |
| GET /api/me/rank/form | 200 | 1 | 14 | 0 | 4.9 | 0.09: Index Scan Backward using idx_rank_days_latest on rank_days rd1_0 → Index Cond: (((sport)::text = 'FOOTBALL'::text) AND ((season_key)::text = '2026-AUTUMN'::text) AND (user_id = 'a0000000-0000-0000-0000-000000000010'::uuid)) |
| GET /api/me/achievements | 200 | 2 | 0 | 0 | 5.7 | 0.28: Aggregate → Index Scan using idx_user_predictions_user on user_predictions up1_0 → Index Cond: (user_id = 'a0000000-0000-0000-0000-000000000010'::uuid) |
| GET /api/me/friends | 200 | 2 | 20 | 0 | 6.2 | 0.08: Sort → Sort Key: accepted_at DESC, id → Sort Method: quicksort  Memory: 25kB → Bitmap Heap Scan on friendships f1_0 |

## Zapytania tła (wołane wprost)

| zapytanie | statements | ms |
|---|---:|---:|
| UserPredictionRepository.findSeasonsAwaitingSettlement | 1 | 30.5 |
| UserPredictionRepository.findSettledPlayersAfter(200) | 1 | 14.4 |
| UserPredictionRepository.sumGlobalPointsByUserIds(200) | 1 | 13.5 |
| PlayerTallyApi.inSeasons(200 graczy, 1 sezon) | 1 | 16.6 |
| PlayerTallyApi.lifetime(200) | 1 | 18.0 |
| UserPredictionRepository.countSeasonPicks | 1 | 2.9 |
| UserPredictionRepository.findByFixtureApiId (bettorsOf, push) | 1 | 37.6 |
| UserPredictionRepository.longestPointsStreak | 1 | 41.6 |
| RankService.recalculate (1 zdarzenie, gracz z ~50 dniami typów) | 68 | 175.8 |
| RankService.recalculate (gracz z 3 dniami typów) | 18 | 34.1 |
| AchievementService.unlockEarned (1 zdarzenie) | 7 | 24.6 |

Wiersze po przeliczeniu rangi gracza audit_16: rank_days=55, rank_changes=3, rozliczone typy meczowe w sezonie=550

## Indeksy bez użycia po tym obciążeniu (pg_stat_user_indexes.idx_scan = 0)

- `user_predictions.idx_user_predictions_settled` (17 MB)
- `rank_days.uq_rank_days` (10 MB)
- `user_predictions.idx_user_predictions_user_competition` (5776 kB)
- `friendships.uq_friendships_pair` (3400 kB)
- `rank_days.pk_rank_days` (3080 kB)
- `friendships.pk_friendships` (2144 kB)
- `player_rank_seasons.idx_player_rank_seasons_ladder` (872 kB)
- `player_statistics.uq_player_statistics_season_team_player` (680 kB)
- `users.uq_users_email` (680 kB)
- `users.uq_users_login` (536 kB)
- `player_statistics.pk_player_statistics` (280 kB)
- `fixture_events.pk_fixture_events` (272 kB)
- `squad_members.pk_squad_members` (152 kB)
- `player_statistics.idx_player_statistics_season_assists` (136 kB)
- `player_statistics.idx_player_statistics_season_goals` (136 kB)
- `group_leagues.uq_group_leagues_active` (96 kB)
- `players.idx_players_team` (88 kB)
- `group_members.uq_group_members_owner` (80 kB)
- `groups.uq_groups_invite_code` (80 kB)
- `group_leagues.pk_group_leagues` (64 kB)
- `fixtures.idx_fixtures_home_team` (56 kB)
- `fixtures.idx_fixtures_away_team` (56 kB)
- `event_publication.idx_event_publication_event` (32 kB)
- `flyway_schema_history.flyway_schema_history_pk` (16 kB)
- `flyway_schema_history.flyway_schema_history_s_idx` (16 kB)
- `leagues.uq_leagues_api_id` (16 kB)
- `seasons.uq_seasons_league_year` (16 kB)
- `seasons.idx_seasons_league` (16 kB)
- `teams.uq_teams_api_id` (16 kB)
- `standings.pk_standings` (16 kB)
- `standings.uq_standings_season_team` (16 kB)
- `point_rulesets.pk_point_rulesets` (16 kB)
- `point_rulesets.uq_point_rulesets_default` (16 kB)
- `rank_changes.pk_rank_changes` (16 kB)
- `rank_changes.idx_rank_changes_user` (16 kB)
- `user_achievements.pk_user_achievements` (16 kB)
- `user_achievements.uq_user_achievements` (16 kB)
- `fixture_lineups.pk_fixture_lineups` (8192 bytes)
- `fixture_lineups.uq_fixture_lineups_fixture_team` (8192 bytes)
- `fixture_lineups.idx_fixture_lineups_fixture` (8192 bytes)
- `fixture_lineups.idx_fixture_lineups_team` (8192 bytes)
- `fixture_lineup_players.pk_fixture_lineup_players` (8192 bytes)
- `fixture_lineup_players.uq_fixture_lineup_players` (8192 bytes)
- `fixture_lineup_players.idx_fixture_lineup_players_lineup` (8192 bytes)
- `fixture_lineup_players.idx_fixture_lineup_players_player` (8192 bytes)
- `fixture_statistics.pk_fixture_statistics` (8192 bytes)
- `fixture_statistics.uq_fixture_statistics_fixture_team` (8192 bytes)
- `fixture_statistics.idx_fixture_statistics_fixture` (8192 bytes)
- `fixture_predictions.pk_fixture_predictions` (8192 bytes)
- `fixture_predictions.uq_fixture_predictions_fixture` (8192 bytes)
- `clean_sheet_backlog.pk_clean_sheet_backlog` (8192 bytes)
- `head_to_head_pairs.pk_head_to_head_pairs` (8192 bytes)
- `refresh_tokens.uq_refresh_tokens_hash` (8192 bytes)
- `refresh_tokens.pk_refresh_tokens` (8192 bytes)
- `user_identities.uq_user_identities_email_subject` (8192 bytes)
- `user_identities.idx_user_identities_email` (8192 bytes)
- `group_season_members.pk_group_season_members` (8192 bytes)
- `group_season_members.uq_group_season_members` (8192 bytes)
- `user_identities.idx_user_identities_user` (8192 bytes)
- `user_identities.uq_user_identities_provider_subject` (8192 bytes)
- `season_market_results.pk_season_market_results` (8192 bytes)
- `season_market_results.uq_season_market_results` (8192 bytes)
- `device_tokens.pk_device_tokens` (8192 bytes)
- `device_tokens.uq_device_tokens_token` (8192 bytes)
- `device_tokens.idx_device_tokens_user` (8192 bytes)
- `notification_settings.pk_notification_settings` (8192 bytes)
- `user_identities.pk_user_identities` (8192 bytes)
- `head_to_head_pairs.uq_head_to_head_pairs` (8192 bytes)
- `head_to_head_matches.pk_head_to_head_matches` (8192 bytes)
- `group_season_members.idx_group_season_members_user` (8192 bytes)
- `clean_sheet_backlog.uq_clean_sheet_backlog` (8192 bytes)
- `head_to_head_matches.uq_head_to_head_matches_fixture` (8192 bytes)
- `head_to_head_matches.idx_head_to_head_matches_pair` (8192 bytes)
- `event_publication.idx_event_publication_incomplete` (8192 bytes)
- `event_publication.event_publication_pkey` (8192 bytes)
- `friend_links.pk_friend_links` (8192 bytes)
- `friend_links.uq_friend_links_code` (8192 bytes)
- `player_reports.pk_player_reports` (8192 bytes)
- `player_reports.uq_player_reports_pair` (8192 bytes)
- `season_team_results.uq_season_team_results` (8192 bytes)
- `clean_sheet_backlog.idx_clean_sheet_backlog_pending` (8192 bytes)
- `player_reports.ix_player_reports_reported` (8192 bytes)
- `player_reports.ix_player_reports_reported_at` (8192 bytes)
- `season_team_results.pk_season_team_results` (8192 bytes)
- `email_login_codes.idx_email_login_codes_email` (8192 bytes)
- `email_login_codes.pk_email_login_codes` (8192 bytes)
- `refresh_tokens.idx_refresh_tokens_user` (8192 bytes)

## Rozmiary tabel i indeksów

| tabela | wiersze | tabela | indeksy |
|---|---:|---:|---:|
| user_predictions | 800490 | 132 MB | 138 MB |
| rank_days | 140000 | 16 MB | 26 MB |
| friendships | 49975 | 4544 kB | 7416 kB |
| player_rank_seasons | 10000 | 1512 kB | 1704 kB |
| player_statistics | 12000 | 1480 kB | 1696 kB |
| users | 10000 | 1232 kB | 1544 kB |
| group_members | 10010 | 832 kB | 1664 kB |
| fixture_events | 11400 | 1088 kB | 656 kB |
| fixtures | 3800 | 592 kB | 688 kB |
| players | 6000 | 656 kB | 440 kB |
| squad_members | 6000 | 360 kB | 584 kB |
| group_leagues | 2000 | 136 kB | 352 kB |
