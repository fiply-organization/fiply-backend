package com.fiply.groups.internal;

import com.fiply.groups.internal.port.CurrentUserPort;
import com.fiply.groups.internal.port.UserDirectoryPort;
import com.fiply.notifications.NotificationsApi;
import com.fiply.notifications.PushMessage;
import com.fiply.shared.events.AdminActionEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminGroupService {

    private static final int MAX_PAGE = 200;
    private static final int TOP_COMPETITIONS = 10;

    private final JdbcTemplate jdbcTemplate;
    private final UserDirectoryPort userDirectoryPort;
    private final NotificationsApi notifications;
    private final CurrentUserPort currentUserPort;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionOperations transactions;
    private final Clock clock;

    public int announce(UUID groupId, String title, String body) {
        UUID adminId = currentUserPort.currentUserId();
        List<UUID> members = jdbcTemplate.queryForList(
                "select user_id from group_members where group_id = ?", UUID.class, groupId);
        if (members.isEmpty()) {
            throw new GroupNotFoundException(groupId);
        }
        notifications.send(members.stream()
                .map(userId -> PushMessage.announcement(userId, title.trim(), body.trim()))
                .toList());
        transactions.executeWithoutResult(status -> eventPublisher.publishEvent(AdminActionEvent.of(adminId,
                "ANNOUNCE", "GROUP", groupId, members.size() + " members: " + title.trim(),
                OffsetDateTime.now(clock))));
        return members.size();
    }

    @Transactional(readOnly = true)
    public AdminGroupPage search(AdminGroupFilter filter, int offset, int limit) {
        String query = filter.query();
        StringBuilder where = new StringBuilder(" where true");
        List<Object> params = new ArrayList<>();
        if (query != null && !query.isBlank()) {
            where.append(" and (lower(g.name) like ? or upper(g.invite_code) = ? or cast(g.id as text) = ?)");
            params.add("%" + query.trim().toLowerCase(Locale.ROOT) + "%");
            params.add(query.trim().toUpperCase(Locale.ROOT));
            params.add(query.trim().toLowerCase(Locale.ROOT));
        }
        if (filter.memberId() != null) {
            where.append(" and exists (select 1 from group_members m where m.group_id = g.id and m.user_id = ?)");
            params.add(filter.memberId());
        }
        if (filter.leagueApiId() != null) {
            where.append(" and exists (select 1 from group_leagues gl where gl.group_id = g.id"
                    + " and gl.finished_at is null and gl.league_api_id = ?)");
            params.add(filter.leagueApiId());
        }
        if (filter.playing() != null) {
            where.append(filter.playing() ? " and exists" : " and not exists")
                    .append(" (select 1 from group_leagues gl where gl.group_id = g.id and gl.finished_at is null)");
        }
        if (filter.minMembers() != null) {
            where.append(" and (select count(*) from group_members m where m.group_id = g.id) >= ?");
            params.add(filter.minMembers());
        }
        if (filter.maxMembers() != null) {
            where.append(" and (select count(*) from group_members m where m.group_id = g.id) <= ?");
            params.add(filter.maxMembers());
        }
        long total = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(*) from groups g" + where, Long.class, params.toArray()));
        List<Object> pageParams = new ArrayList<>(params);
        pageParams.add(Math.max(offset, 0));
        pageParams.add(Math.clamp(limit, 1, MAX_PAGE));
        List<RawRow> rows = jdbcTemplate.query("""
                        select * from (
                        select g.id, g.name, g.created_at,
                               (select count(*) from group_members m where m.group_id = g.id) as member_count,
                               (select m.user_id from group_members m
                                 where m.group_id = g.id and m.role = 'OWNER' limit 1) as owner_id,
                               array(select gl.league_api_id from group_leagues gl
                                      where gl.group_id = g.id and gl.finished_at is null
                                      order by gl.league_api_id) as league_api_ids
                        from groups g""" + where + ") found order by " + filter.sort().orderBy(filter.direction())
                        + " offset ? limit ?",
                (row, rowNum) -> new RawRow(row.getObject("id", UUID.class), row.getString("name"),
                        row.getLong("member_count"), row.getObject("owner_id", UUID.class),
                        longs(row, "league_api_ids"), row.getObject("created_at", OffsetDateTime.class)),
                pageParams.toArray());
        Map<UUID, UserDirectoryPort.PlayerProfile> owners = userDirectoryPort.profiles(
                rows.stream().map(RawRow::ownerId).filter(Objects::nonNull).distinct().toList());
        return new AdminGroupPage(total, rows.stream()
                .map(row -> {
                    UserDirectoryPort.PlayerProfile owner = row.ownerId() == null ? null : owners.get(row.ownerId());
                    return new AdminGroupPage.Row(row.id(), row.name(), row.memberCount(), row.ownerId(),
                            owner == null ? null : owner.login(), row.leagueApiIds(), row.createdAt());
                })
                .toList());
    }

    @Transactional(readOnly = true)
    public AdminGroupStats stats() {
        AdminGroupStats counts = jdbcTemplate.queryForObject("""
                        with sizes as (
                            select g.id, g.created_at, coalesce(g.member_limit, ?) as member_limit,
                                   (select count(*) from group_members m where m.group_id = g.id) as members,
                                   exists (select 1 from group_leagues gl
                                            where gl.group_id = g.id and gl.finished_at is null) as playing
                            from groups g
                        )
                        select count(*) as groups,
                               count(*) filter (where created_at >= now() - interval '7 days') as last_7,
                               count(*) filter (where created_at >= now() - interval '30 days') as last_30,
                               coalesce(round(avg(members), 2), 0) as average_members,
                               count(*) filter (where members >= member_limit) as full_groups,
                               count(*) filter (where members = 1) as solo,
                               count(*) filter (where not playing) as without_competition,
                               (select count(distinct user_id) from group_members) as players
                        from sizes
                        """,
                (row, rowNum) -> new AdminGroupStats(row.getLong("groups"), row.getLong("last_7"),
                        row.getLong("last_30"), row.getObject("average_members", BigDecimal.class),
                        row.getLong("full_groups"), row.getLong("solo"), row.getLong("without_competition"),
                        row.getLong("players"), List.of()),
                GroupLimits.MEMBERS);
        List<AdminGroupStats.Competition> top = jdbcTemplate.query("""
                        select league_api_id, count(distinct group_id) as groups
                        from group_leagues
                        where finished_at is null
                        group by league_api_id
                        order by groups desc, league_api_id
                        limit ?
                        """,
                (row, rowNum) -> new AdminGroupStats.Competition(row.getLong("league_api_id"), row.getLong("groups")),
                TOP_COMPETITIONS);
        return new AdminGroupStats(counts.groups(), counts.createdLast7Days(), counts.createdLast30Days(),
                counts.averageMembers(), counts.full(), counts.solo(), counts.withoutCompetition(),
                counts.playersInGroups(), top);
    }

    private static List<Long> longs(ResultSet row, String column) throws SQLException {
        Array array = row.getArray(column);
        return array == null ? List.of() : Arrays.stream((Long[]) array.getArray()).toList();
    }

    private record RawRow(UUID id, String name, long memberCount, UUID ownerId, List<Long> leagueApiIds,
                          OffsetDateTime createdAt) {
    }
}
