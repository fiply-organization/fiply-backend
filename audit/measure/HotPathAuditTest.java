package com.fiply;

import com.fiply.achievements.internal.AchievementService;
import com.fiply.predictions.PlayerTallyApi;
import com.fiply.ranks.internal.RankService;
import com.fiply.predictions.internal.domain.UserPredictionRepository;
import com.fiply.shared.game.CompetitionSeason;
import jakarta.persistence.EntityManagerFactory;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.domain.Limit;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

import javax.sql.DataSource;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

@SpringBootTest(properties = {"football.sync.enabled=false", "spring.cache.type=none",
        "app.auth.code-sends.spacing=0s", "spring.jpa.properties.hibernate.generate_statistics=true",
        "logging.level.org.hibernate.engine.internal.StatisticalLoggingSessionEventListener=WARN"})
@Import(HotPathAuditTest.AuditContainers.class)
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class HotPathAuditTest {

    static final UUID ME = user(16);
    static final UUID GROUP = UUID.fromString("b0000000-0000-0000-0000-000000000003");
    static final long LEAGUE = 990007L;
    static final long TODAY_FIXTURE = 9907192L;
    static final long FINISHED_FIXTURE = 9907185L;
    static final Path OUT = Path.of(System.getenv().getOrDefault("AUDIT_OUT", "build/audit"));

    @TestConfiguration(proxyBeanMethods = false)
    static class AuditContainers {

        @Bean
        @ServiceConnection
        PostgreSQLContainer postgresContainer() {
            return new PostgreSQLContainer(DockerImageName.parse("postgres:16-alpine"))
                    .withCommand("postgres", "-c", "fsync=off",
                            "-c", "shared_preload_libraries=auto_explain",
                            "-c", "auto_explain.log_min_duration=0",
                            "-c", "auto_explain.log_analyze=on",
                            "-c", "auto_explain.log_buffers=on",
                            "-c", "auto_explain.log_timing=on",
                            "-c", "track_io_timing=on");
        }

        @Bean
        @ServiceConnection(name = "redis")
        GenericContainer<?> redisContainer() {
            return new GenericContainer<>(DockerImageName.parse("redis:7-alpine")).withExposedPorts(6379);
        }
    }

    @Autowired WebApplicationContext context;
    @Autowired EntityManagerFactory entityManagerFactory;
    @Autowired DataSource dataSource;
    @Autowired JdbcTemplate jdbc;
    @Autowired StringRedisTemplate redis;
    @Autowired PostgreSQLContainer postgres;
    @Autowired UserPredictionRepository predictions;
    @Autowired PlayerTallyApi tallyApi;
    @Autowired RankService rankService;
    @Autowired AchievementService achievementService;

    MockMvc mvc;
    Statistics statistics;
    final StringBuilder report = new StringBuilder();
    final StringBuilder plans = new StringBuilder();

    static UUID user(int number) {
        return UUID.fromString("a0000000-0000-0000-0000-" + String.format("%012x", number));
    }

    @BeforeAll
    void seed() throws Exception {
        long started = System.nanoTime();
        try (Connection connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("audit/volume-seed.sql"));
            ClassPathResource candidates = new ClassPathResource("audit/candidates.sql");
            if (candidates.exists()) {
                ScriptUtils.executeSqlScript(connection, candidates);
            }
        }
        long seededMs = (System.nanoTime() - started) / 1_000_000;
        List<Map<String, Object>> totals = jdbc.queryForList(
                "select user_id, sum(global_points) as points from user_predictions group by user_id");
        redis.executePipelined((org.springframework.data.redis.core.RedisCallback<Object>) connection -> {
            for (Map<String, Object> row : totals) {
                connection.zSetCommands().zAdd("leaderboard:global".getBytes(StandardCharsets.UTF_8),
                        ((Number) row.get("points")).doubleValue(),
                        row.get("user_id").toString().getBytes(StandardCharsets.UTF_8));
            }
            return null;
        });
        redis.opsForValue().set("leaderboard:global:previous:at", String.valueOf(System.currentTimeMillis() - 86_400_000L));
        redis.copy("leaderboard:global", "leaderboard:global:previous", true);
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        statistics = entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
        report.append("# Pomiar hot pathów\n\nSeed: ").append(seededMs).append(" ms. Wiersze: ")
                .append(jdbc.queryForObject("select count(*) from user_predictions", Long.class)).append(" user_predictions, ")
                .append(jdbc.queryForObject("select count(*) from fixtures", Long.class)).append(" fixtures, ")
                .append(jdbc.queryForObject("select count(*) from users", Long.class)).append(" users, ")
                .append(jdbc.queryForObject("select count(*) from player_statistics", Long.class)).append(" player_statistics.\n\n")
                .append("| endpoint | status | statements | entities loaded | collections fetched | median ms (3 ciepłe) | najwolniejsze zapytanie (ms, auto_explain) |\n")
                .append("|---|---:|---:|---:|---:|---:|---|\n");
    }

    @Test
    void measureHotPaths() throws Exception {
        LocalDate today = LocalDate.now(ZoneId.of("Europe/Warsaw"));
        String month = YearMonth.from(today).toString();
        measure("GET /api/competitions/counts", get("/api/competitions/counts").param("date", today.toString()));
        measure("GET /api/me/fixtures/days", get("/api/me/fixtures/days").param("month", month));
        measure("GET /api/competitions/{id}/fixtures", get("/api/competitions/" + LEAGUE + "/fixtures").param("date", today.toString()));
        measure("GET /api/me/predictions", get("/api/me/predictions"));
        measure("GET /api/me/predictions?started=true", get("/api/me/predictions").param("started", "true"));
        measure("GET /api/me/season-markets", get("/api/me/season-markets"));
        measure("GET /api/competitions/{id}/season-markets", get("/api/competitions/" + LEAGUE + "/season-markets"));
        measure("GET /api/me/stats", get("/api/me/stats"));
        measure("GET /api/me/stats/competitions", get("/api/me/stats/competitions"));
        measure("GET /api/fixtures/{id}", get("/api/fixtures/" + TODAY_FIXTURE));
        measure("GET /api/fixtures/{id}/players", get("/api/fixtures/" + TODAY_FIXTURE + "/players"));
        measure("GET /api/fixtures/{id}/lineups", get("/api/fixtures/" + TODAY_FIXTURE + "/lineups"));
        measure("GET /api/fixtures/{id}/stats", get("/api/fixtures/" + FINISHED_FIXTURE + "/stats"));
        measure("GET /api/fixtures/{id}/form", get("/api/fixtures/" + TODAY_FIXTURE + "/form"));
        measure("GET /api/fixtures/{id}/events", get("/api/fixtures/" + FINISHED_FIXTURE + "/events"));
        measure("GET /api/fixtures/{id}/my-prediction", get("/api/fixtures/" + TODAY_FIXTURE + "/my-prediction"));
        measure("GET /api/fixtures/{id}/predictions/distribution", get("/api/fixtures/" + FINISHED_FIXTURE + "/predictions/distribution"));
        measure("GET /api/fixtures/{id}/ranking", get("/api/fixtures/" + FINISHED_FIXTURE + "/ranking"));
        measure("GET /api/fixtures/{id}/prediction/result", get("/api/fixtures/" + FINISHED_FIXTURE + "/prediction/result"));
        measure("PUT /api/fixtures/{id}/prediction", put("/api/fixtures/" + TODAY_FIXTURE + "/prediction")
                .contentType("application/json").content("{\"homeGoals\":2,\"awayGoals\":1}"));
        measure("GET /api/competitions/{id}/standings", get("/api/competitions/" + LEAGUE + "/standings"));
        measure("GET /api/competitions/{id}/leaders", get("/api/competitions/" + LEAGUE + "/leaders"));
        measure("GET /api/competitions/{id}/players?search=pl", get("/api/competitions/" + LEAGUE + "/players").param("search", "pl"));
        measure("GET /api/sports/football/competitions", get("/api/sports/football/competitions"));
        measure("GET /api/leaderboard (global)", get("/api/leaderboard"));
        measure("GET /api/leaderboard?around=ME", get("/api/leaderboard").param("around", "ME"));
        measure("GET /api/leaderboard?scope=FRIENDS", get("/api/leaderboard").param("scope", "FRIENDS"));
        measure("GET /api/leaderboard?groupId=", get("/api/leaderboard").param("groupId", GROUP.toString()));
        measure("GET /api/leaderboard/ladder", get("/api/leaderboard/ladder"));
        measure("GET /api/leaderboard/ladder?around=ME", get("/api/leaderboard/ladder").param("around", "ME"));
        measure("GET /api/me/groups", get("/api/me/groups"));
        measure("GET /api/groups/{id}", get("/api/groups/" + GROUP));
        measure("GET /api/me/rank", get("/api/me/rank"));
        measure("GET /api/me/rank/form", get("/api/me/rank/form"));
        measure("GET /api/me/achievements", get("/api/me/achievements"));
        measure("GET /api/me/friends", get("/api/me/friends"));

        report.append("\n## Zapytania tła (wołane wprost)\n\n| zapytanie | statements | ms |\n|---|---:|---:|\n");
        background("UserPredictionRepository.findSeasonsAwaitingSettlement", predictions::findSeasonsAwaitingSettlement);
        background("UserPredictionRepository.findSettledPlayersAfter(200)",
                () -> predictions.findSettledPlayersAfter(new UUID(0, 0), Limit.of(200)));
        List<UUID> twoHundred = new ArrayList<>();
        for (int i = 1; i <= 200; i++) {
            twoHundred.add(user(i));
        }
        background("UserPredictionRepository.sumGlobalPointsByUserIds(200)", () -> predictions.sumGlobalPointsByUserIds(twoHundred));
        background("PlayerTallyApi.inSeasons(200 graczy, 1 sezon)",
                () -> tallyApi.inSeasons(twoHundred, List.of(new CompetitionSeason(LEAGUE, 2026))));
        background("PlayerTallyApi.lifetime(200)", () -> tallyApi.lifetime(twoHundred));
        background("UserPredictionRepository.countSeasonPicks", () -> predictions.countSeasonPicks(LEAGUE, 2026));
        background("UserPredictionRepository.findByFixtureApiId (bettorsOf, push)", () -> predictions.findByFixtureApiId(FINISHED_FIXTURE));
        background("UserPredictionRepository.longestPointsStreak", () -> predictions.longestPointsStreak(ME));
        background("RankService.recalculate (1 zdarzenie, gracz z ~50 dniami typów)", () -> {
            rankService.recalculate(ME);
            return null;
        });
        background("RankService.recalculate (gracz z 3 dniami typów)", () -> {
            rankService.recalculate(user(17));
            return null;
        });
        background("AchievementService.unlockEarned (1 zdarzenie)", () -> {
            achievementService.unlockEarned(ME);
            return null;
        });
        report.append("\nWiersze po przeliczeniu rangi gracza audit_16: rank_days=")
                .append(jdbc.queryForObject("select count(*) from rank_days where user_id = ?", Long.class, ME))
                .append(", rank_changes=")
                .append(jdbc.queryForObject("select count(*) from rank_changes where user_id = ?", Long.class, ME))
                .append(", rozliczone typy meczowe w sezonie=")
                .append(jdbc.queryForObject("select count(*) from user_predictions where user_id = ? and settled_at is not null", Long.class, ME))
                .append("\n");

        report.append("\n## Indeksy bez użycia po tym obciążeniu (pg_stat_user_indexes.idx_scan = 0)\n\n");
        jdbc.queryForList("""
                        select relname, indexrelname, idx_scan, pg_size_pretty(pg_relation_size(indexrelid)) as size
                        from pg_stat_user_indexes
                        where idx_scan = 0 and schemaname = 'public'
                        order by pg_relation_size(indexrelid) desc""")
                .forEach(row -> report.append("- `").append(row.get("relname")).append(".")
                        .append(row.get("indexrelname")).append("` (").append(row.get("size")).append(")\n"));
        report.append("\n## Rozmiary tabel i indeksów\n\n| tabela | wiersze | tabela | indeksy |\n|---|---:|---:|---:|\n");
        jdbc.queryForList("""
                        select c.relname, c.reltuples::bigint as rows, pg_size_pretty(pg_relation_size(c.oid)) as heap,
                               pg_size_pretty(pg_indexes_size(c.oid)) as idx
                        from pg_class c join pg_namespace n on n.oid = c.relnamespace
                        where n.nspname = 'public' and c.relkind = 'r'
                        order by pg_total_relation_size(c.oid) desc limit 12""")
                .forEach(row -> report.append("| ").append(row.get("relname")).append(" | ").append(row.get("rows"))
                        .append(" | ").append(row.get("heap")).append(" | ").append(row.get("idx")).append(" |\n"));

        Files.createDirectories(OUT);
        Files.writeString(OUT.resolve("hot-paths.md"), report.toString());
        Files.writeString(OUT.resolve("plans.txt"), plans.toString());
    }

    private void measure(String label, RequestBuilder request) throws Exception {
        org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder builder =
                (org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder) request;
        builder.with(jwt().jwt(token -> token.subject(ME.toString())));
        execute(builder);
        long[] times = new long[3];
        int logStart = postgres.getLogs().length();
        statistics.clear();
        int status = 0;
        for (int i = 0; i < 3; i++) {
            long t0 = System.nanoTime();
            status = execute(builder).getResponse().getStatus();
            times[i] = (System.nanoTime() - t0) / 1_000;
        }
        long statements = statistics.getPrepareStatementCount() / 3;
        long entities = statistics.getEntityLoadCount() / 3;
        long collections = statistics.getCollectionFetchCount() / 3;
        Arrays.sort(times);
        String slowest = slowestPlan(label, postgres.getLogs().substring(logStart));
        report.append("| ").append(label).append(" | ").append(status).append(" | ").append(statements).append(" | ")
                .append(entities).append(" | ").append(collections).append(" | ")
                .append(String.format("%.1f", times[1] / 1000.0)).append(" | ").append(slowest).append(" |\n");
    }

    private MvcResult execute(RequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn();
    }

    private void background(String label, Supplier<?> call) {
        int logStart = postgres.getLogs().length();
        statistics.clear();
        long t0 = System.nanoTime();
        call.get();
        long micros = (System.nanoTime() - t0) / 1_000;
        report.append("| ").append(label).append(" | ").append(statistics.getPrepareStatementCount()).append(" | ")
                .append(String.format("%.1f", micros / 1000.0)).append(" |\n");
        slowestPlan(label, postgres.getLogs().substring(logStart));
    }

    private static final Pattern ENTRY = Pattern.compile(
            "LOG:\\s+duration: ([0-9.]+) ms\\s+plan:\\s*\\n(.*?)(?=\\n\\d{4}-\\d{2}-\\d{2} |\\z)", Pattern.DOTALL);

    private String slowestPlan(String label, String log) {
        Matcher matcher = ENTRY.matcher(log);
        double worst = -1;
        String worstPlan = "";
        int count = 0;
        List<String> all = new ArrayList<>();
        while (matcher.find()) {
            double ms = Double.parseDouble(matcher.group(1));
            String plan = matcher.group(2);
            count++;
            all.add(String.format("-- %.3f ms%n%s%n", ms, plan));
            if (ms > worst) {
                worst = ms;
                worstPlan = plan;
            }
        }
        plans.append("\n\n========== ").append(label).append(" (").append(count).append(" planów) ==========\n");
        all.forEach(plans::append);
        if (worst < 0) {
            return "-";
        }
        String nodes = worstPlan.lines()
                .map(String::strip)
                .filter(line -> line.startsWith("->") || line.matches("^(Seq Scan|Index|Bitmap|Limit|Sort|Hash|Nested|Aggregate|GroupAggregate|HashAggregate|Unique|Result|WindowAgg|CTE|Subquery|Merge|Gather|Incremental).*"))
                .map(line -> line.replaceFirst("^->\\s*", "").replaceAll("\\s*\\(cost=.*", ""))
                .limit(4)
                .reduce((a, b) -> a + " → " + b)
                .orElse("");
        return String.format("%.2f: %s", worst, nodes.replace("|", "/"));
    }
}
