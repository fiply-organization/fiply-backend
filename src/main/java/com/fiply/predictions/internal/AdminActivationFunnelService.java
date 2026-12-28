package com.fiply.predictions.internal;

import com.fiply.predictions.internal.AdminActivationFunnel.Step;
import com.fiply.predictions.internal.AdminActivationFunnel.StepRow;
import com.fiply.predictions.internal.port.GroupContextPort;
import com.fiply.predictions.internal.port.UserDirectoryPort;
import com.fiply.shared.StatsRange;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AdminActivationFunnelService {

    private final JdbcTemplate jdbcTemplate;
    private final UserDirectoryPort userDirectoryPort;
    private final GroupContextPort groupContextPort;
    private final Clock clock;

    @Value("${app.display-zone:Europe/Warsaw}")
    private String displayZone;

    @Transactional(readOnly = true)
    public AdminActivationFunnel funnel(LocalDate from, LocalDate to) {
        ZoneId zone = ZoneId.of(displayZone);
        StatsRange range = StatsRange.of(from, to, LocalDate.now(clock.withZone(zone)));
        Set<UUID> accounts = userDirectoryPort.accountsCreatedBetween(
                range.from().atStartOfDay(zone).toOffsetDateTime(),
                range.endExclusive().atStartOfDay(zone).toOffsetDateTime());
        GroupContextPort.GroupActivity groups = groupContextPort.activityAmong(accounts);
        Set<UUID> reached = new HashSet<>(accounts);
        List<StepRow> steps = new ArrayList<>();
        steps.add(step(Step.PREDICTED, predictorsAmong(accounts), reached));
        steps.add(step(Step.JOINED_GROUP, groups.members(), reached));
        steps.add(step(Step.INVITED, groups.inviters(), reached));
        return new AdminActivationFunnel(range.from(), range.to(), accounts.size(), groups.invitersCountedFrom(),
                steps);
    }

    private static StepRow step(Step step, Set<UUID> players, Set<UUID> reached) {
        reached.retainAll(players);
        return new StepRow(step, reached.size(), players.size());
    }

    private Set<UUID> predictorsAmong(Set<UUID> accounts) {
        String[] ids = accounts.stream().map(UUID::toString).toArray(String[]::new);
        return Set.copyOf(jdbcTemplate.queryForList(
                "select distinct user_id from user_predictions where user_id = any (?::uuid[])", UUID.class,
                (Object) ids));
    }
}
