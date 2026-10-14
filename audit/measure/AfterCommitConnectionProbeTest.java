package com.fiply;

import com.fiply.users.internal.domain.UserRepository;
import com.zaxxer.hikari.HikariDataSource;
import jakarta.persistence.EntityManagerFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

import javax.sql.DataSource;
import java.nio.file.Files;
import java.nio.file.Path;

@IntegrationTest
@Import(AfterCommitConnectionProbeTest.ProbeConfig.class)
class AfterCommitConnectionProbeTest {

    record Ping(boolean queryAfterCommit) {
    }

    static class Probe {
        final HikariDataSource pool;
        final EntityManagerFactory emf;
        final UserRepository users;
        final StringBuilder report = new StringBuilder();

        Probe(HikariDataSource pool, EntityManagerFactory emf, UserRepository users) {
            this.pool = pool;
            this.emf = emf;
            this.users = users;
        }

        String report() {
            return report.toString();
        }

        @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
        void on(Ping ping) {
            int before = pool.getHikariPoolMXBean().getActiveConnections();
            boolean entityManagerBound = TransactionSynchronizationManager.hasResource(emf);
            if (ping.queryAfterCommit()) {
                users.count();
            }
            int after = pool.getHikariPoolMXBean().getActiveConnections();
            report.append("| ").append(ping.queryAfterCommit() ? "tak" : "nie")
                    .append(" | ").append(before)
                    .append(" | ").append(entityManagerBound)
                    .append(" | ").append(after).append(" |\n");
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ProbeConfig {
        @Bean
        Probe afterCommitProbe(DataSource dataSource, EntityManagerFactory emf, UserRepository users) throws Exception {
            return new Probe(dataSource.unwrap(HikariDataSource.class), emf, users);
        }
    }

    @Autowired TransactionTemplate transactions;
    @Autowired ApplicationEventPublisher events;
    @Autowired UserRepository users;
    @Autowired Probe probe;
    @Autowired DataSource dataSource;

    @Test
    void measuresConnectionsHeldDuringAfterCommit() throws Exception {
        HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
        int idle = pool.getHikariPoolMXBean().getActiveConnections();
        for (boolean queryAfterCommit : new boolean[] {false, true}) {
            transactions.executeWithoutResult(status -> {
                users.count();
                events.publishEvent(new Ping(queryAfterCommit));
            });
        }
        int afterAll = pool.getHikariPoolMXBean().getActiveConnections();
        String text = "# Połączenie z bazą w fazie AFTER_COMMIT\n\n"
                + "Aktywne połączenia przed transakcją: " + idle + ", po wszystkim: " + afterAll + ".\n\n"
                + "| zapytanie w listenerze | aktywne na wejściu do listenera | EntityManager wciąż związany z wątkiem | aktywne po zapytaniu |\n"
                + "|---|---:|---|---:|\n" + probe.report() + "\nKlasa beana: " + probe.getClass().getName() + "\n";
        Path out = Path.of(System.getenv().getOrDefault("AUDIT_OUT", "build/audit"));
        Files.createDirectories(out);
        Files.writeString(out.resolve("after-commit.md"), text);
    }
}
