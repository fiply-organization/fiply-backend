package com.fiply.users.internal;

import com.fiply.shared.StatsGrain;
import com.fiply.shared.StatsRange;
import com.fiply.users.internal.domain.User;
import com.fiply.users.internal.domain.UserIdentity;
import com.fiply.users.internal.domain.UserIdentityRepository;
import com.fiply.users.internal.domain.UserRepository;
import com.fiply.users.internal.identity.Provider;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AdminUserService {

    private static final int MAX_PAGE = 200;
    private static final int STATS_DAYS = 30;

    private final UserRepository userRepository;
    private final UserIdentityRepository identityRepository;
    private final JdbcTemplate jdbcTemplate;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminUserPage search(AdminUserFilter filter, int offset, int limit) {
        StringBuilder where = new StringBuilder();
        List<Object> params = new ArrayList<>();
        if (filter.status() == null) {
            where.append(" where u.status <> 'DELETED'");
        } else {
            where.append(" where u.status = ?");
            params.add(filter.status().name());
        }
        if (filter.query() != null && !filter.query().isBlank()) {
            String query = filter.query().trim().toLowerCase(Locale.ROOT);
            where.append(" and (cast(u.id as text) = ? or lower(u.email) like ? or lower(u.login) like ?)");
            params.addAll(List.of(query, "%" + query + "%", "%" + query + "%"));
        }
        if (filter.role() != null) {
            where.append(" and u.role = ?");
            params.add(filter.role().name());
        }
        if (filter.client() != null) {
            where.append(" and u.last_seen_client = ?");
            params.add(filter.client().name());
        }
        if (filter.named() != null) {
            where.append(" and u.login_generated = ?");
            params.add(!filter.named());
        }
        long total = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(*) from users u" + where, Long.class, params.toArray()));
        params.add(Math.max(offset, 0));
        params.add(Math.clamp(limit, 1, MAX_PAGE));
        List<UUID> ids = jdbcTemplate.queryForList("select u.id from users u" + where
                + " order by " + filter.sort().orderBy(filter.direction()) + " offset ? limit ?",
                UUID.class, params.toArray());
        Map<UUID, User> users = userRepository.findByIdIn(ids).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return new AdminUserPage(total, ids.stream().map(users::get).filter(Objects::nonNull)
                .map(user -> view(user, List.of())).toList());
    }

    @Transactional(readOnly = true)
    public AdminUserView detail(UUID userId) {
        User user = userRepository.findById(userId).orElseThrow(() -> new PlayerNotFoundException(userId));
        return view(user, identityRepository.findByUserId(userId).stream()
                .map(UserIdentity::getProvider)
                .distinct()
                .sorted()
                .toList());
    }

    @Transactional(readOnly = true)
    public AdminUserStats stats() {
        Map<String, Long> counts = jdbcTemplate.queryForObject("""
                select count(*) filter (where status <> 'DELETED') as accounts,
                       count(*) filter (where status <> 'DELETED' and login_generated) as without_nickname,
                       count(*) filter (where status = 'SUSPENDED') as suspended,
                       count(*) filter (where status = 'DELETED') as deleted,
                       count(*) filter (where status <> 'DELETED' and role = 'ADMIN') as admins
                from users
                """, (row, rowNum) -> Map.of(
                "accounts", row.getLong("accounts"),
                "withoutNickname", row.getLong("without_nickname"),
                "suspended", row.getLong("suspended"),
                "deleted", row.getLong("deleted"),
                "admins", row.getLong("admins")));
        LocalDate today = LocalDate.now(clock.withZone(ZoneId.of(displayZone)));
        LocalDate first = today.minusDays(STATS_DAYS - 1L);
        Map<LocalDate, Long> perDay = new HashMap<>();
        jdbcTemplate.query("""
                        select (created_at at time zone ?)::date as day, count(*) as accounts
                        from users
                        where (created_at at time zone ?)::date >= ?
                        group by 1
                        """,
                row -> {
                    perDay.put(row.getObject("day", LocalDate.class), row.getLong("accounts"));
                }, displayZone, displayZone, first);
        List<AdminUserStats.SignUpDay> days = Stream.iterate(first, day -> !day.isAfter(today), day -> day.plusDays(1))
                .map(day -> new AdminUserStats.SignUpDay(day, perDay.getOrDefault(day, 0L)))
                .toList();
        return new AdminUserStats(counts.get("accounts"), counts.get("withoutNickname"), counts.get("suspended"),
                counts.get("deleted"), counts.get("admins"),
                sinceDay(days, today), sinceDay(days, today.minusDays(6)), sinceDay(days, first), days);
    }

    @Transactional(readOnly = true)
    public AdminUserSeries series(LocalDate from, LocalDate to, StatsGrain grain) {
        ZoneId zone = ZoneId.of(displayZone);
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(zone)));
        StatsGrain used = grain.within(range);
        Map<LocalDateTime, AdminUserSeries.Day> perSlot = new HashMap<>();
        jdbcTemplate.query("""
                        select date_trunc(?, created_at at time zone ?) as slot,
                               count(*) as sign_ups,
                               count(*) filter (where signup_client = 'ANDROID') as android,
                               count(*) filter (where signup_client = 'IOS') as ios,
                               count(*) filter (where signup_client = 'WEB') as web,
                               count(*) filter (where status = 'DELETED') as deleted
                        from users
                        where created_at >= (?::date)::timestamp at time zone ?
                          and created_at < (?::date)::timestamp at time zone ?
                        group by 1
                        """,
                row -> {
                    LocalDateTime slot = row.getObject("slot", LocalDateTime.class);
                    long signUps = row.getLong("sign_ups");
                    long android = row.getLong("android");
                    long ios = row.getLong("ios");
                    long web = row.getLong("web");
                    perSlot.put(slot, new AdminUserSeries.Day(slot.toLocalDate(), slot, signUps, android, ios, web,
                            signUps - android - ios - web, row.getLong("deleted")));
                }, used.unit(), displayZone, range.from(), displayZone, range.endExclusive(), displayZone);
        AdminUserSeries.Before before = Objects.requireNonNull(jdbcTemplate.queryForObject("""
                        select count(*) as accounts, count(*) filter (where status <> 'DELETED') as active
                        from users where created_at < (?::date)::timestamp at time zone ?
                        """,
                (row, rowNum) -> new AdminUserSeries.Before(row.getLong("accounts"), row.getLong("active")),
                range.from(), displayZone));
        AdminUserSeries.LastSeen lastSeen = jdbcTemplate.queryForObject("""
                        select count(*) filter (where last_seen_at >= now() - interval '1 day') as day,
                               count(*) filter (where last_seen_at < now() - interval '1 day'
                                   and last_seen_at >= now() - interval '7 days') as week,
                               count(*) filter (where last_seen_at < now() - interval '7 days'
                                   and last_seen_at >= now() - interval '30 days') as month,
                               count(*) filter (where last_seen_at < now() - interval '30 days'
                                   and last_seen_at >= now() - interval '90 days') as quarter,
                               count(*) filter (where last_seen_at < now() - interval '90 days') as older,
                               count(*) filter (where last_seen_at is null) as never
                        from users
                        where status <> 'DELETED'
                        """,
                (row, rowNum) -> new AdminUserSeries.LastSeen(row.getLong("day"), row.getLong("week"),
                        row.getLong("month"), row.getLong("quarter"), row.getLong("older"), row.getLong("never")));
        return new AdminUserSeries(range.from(), range.to(), used, before.accounts(), before.active(),
                used.slots(range, zone, clock.instant()).stream()
                        .map(slot -> perSlot.getOrDefault(slot,
                                new AdminUserSeries.Day(slot.toLocalDate(), slot, 0, 0, 0, 0, 0, 0)))
                        .toList(),
                segments("""
                        select i.provider as key, count(distinct u.id) as accounts
                        from users u join user_identities i on i.user_id = u.id
                        where u.status <> 'DELETED'
                        group by 1 order by 2 desc
                        """),
                segments("""
                        select language as key, count(*) as accounts
                        from users where status <> 'DELETED'
                        group by 1 order by 2 desc
                        """),
                segments("""
                        select coalesce(last_seen_client, 'NONE') as key, count(*) as accounts
                        from users where status <> 'DELETED'
                        group by 1 order by 2 desc
                        """),
                lastSeen);
    }

    private List<AdminUserSeries.Segment> segments(String sql) {
        return jdbcTemplate.query(sql,
                (row, rowNum) -> new AdminUserSeries.Segment(row.getString("key"), row.getLong("accounts")));
    }

    private static long sinceDay(List<AdminUserStats.SignUpDay> days, LocalDate from) {
        return days.stream().filter(day -> !day.day().isBefore(from)).mapToLong(AdminUserStats.SignUpDay::accounts).sum();
    }

    private static AdminUserView view(User user, List<Provider> providers) {
        return new AdminUserView(user.getId(), user.getLogin(), !user.isLoginGenerated(), user.getEmail(),
                user.getRole(), user.getStatus(), user.getPoints(), user.getCreatedAt(), user.getSuspendedAt(),
                user.getSuspensionReason(), user.getSuspendedUntil(), providers, user.getSignupClient(), user.getLastSeenAt(),
                user.getLastSeenClient(), user.isDemo());
    }
}
