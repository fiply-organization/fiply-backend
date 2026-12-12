package com.fiply.users.internal;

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
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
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
    public AdminUserPage search(String query, int offset, int limit) {
        String pattern = "%" + (query == null ? "" : query.trim().toLowerCase(Locale.ROOT)) + "%";
        UUID exact = asUuid(query);
        String exactId = exact == null ? null : exact.toString();
        int size = Math.clamp(limit, 1, MAX_PAGE);
        List<User> users = userRepository.searchForAdmin(pattern, exactId, Math.max(offset, 0), size);
        return new AdminUserPage(userRepository.countForAdmin(pattern, exactId),
                users.stream().map(user -> view(user, List.of())).toList());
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

    private static long sinceDay(List<AdminUserStats.SignUpDay> days, LocalDate from) {
        return days.stream().filter(day -> !day.day().isBefore(from)).mapToLong(AdminUserStats.SignUpDay::accounts).sum();
    }

    private static UUID asUuid(String query) {
        try {
            return query == null ? null : UUID.fromString(query.trim());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static AdminUserView view(User user, List<Provider> providers) {
        return new AdminUserView(user.getId(), user.getLogin(), !user.isLoginGenerated(), user.getEmail(),
                user.getRole(), user.getStatus(), user.getPoints(), user.getCreatedAt(), user.getSuspendedAt(),
                user.getSuspensionReason(), user.getSuspendedUntil(), providers, user.getSignupClient(), user.getLastSeenAt(),
                user.getLastSeenClient(), user.isDemo());
    }
}
