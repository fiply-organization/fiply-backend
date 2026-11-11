package com.fiply.predictions.internal;

import com.fiply.IntegrationTest;
import com.fiply.predictions.internal.port.FixturePort;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doAnswer;

@IntegrationTest
class NarrowReadTransactionsIntegrationTest {

    @MockitoSpyBean
    FixturePort fixturePort;

    @Autowired
    PredictionQueryService queryService;

    @Autowired
    PredictionDistributionService distributionService;

    private final List<Boolean> transactionOpenWhileCallingFootball = new ArrayList<>();

    @BeforeEach
    void watchTheCallsIntoFootball() {
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(Jwt.withTokenValue("t")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build()));
        doAnswer(invocation -> {
            transactionOpenWhileCallingFootball.add(TransactionSynchronizationManager.isActualTransactionActive());
            return invocation.callRealMethod();
        }).when(fixturePort).listFixtures(any(LocalDate.class), any());
        doAnswer(invocation -> {
            transactionOpenWhileCallingFootball.add(TransactionSynchronizationManager.isActualTransactionActive());
            return invocation.callRealMethod();
        }).when(fixturePort).listFixtures(any(YearMonth.class), any());
        doAnswer(invocation -> {
            transactionOpenWhileCallingFootball.add(TransactionSynchronizationManager.isActualTransactionActive());
            return invocation.callRealMethod();
        }).when(fixturePort).find(anyLong());
    }

    @AfterEach
    void signOut() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void theBusiestReadsDoNotHoldAConnectionWhileAskingAnotherModule() {
        queryService.competitionCounts(LocalDate.parse("2031-03-04"), null, null, null);
        queryService.fixtureDays(YearMonth.parse("2031-03"), null, null, null);
        catchThrowable(() -> distributionService.distribution(987654321L, null));

        assertThat(transactionOpenWhileCallingFootball).hasSize(3).containsOnly(false);
    }
}
