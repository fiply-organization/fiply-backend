package com.fiply.config;

import org.apache.tomcat.util.http.InvalidParameterException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.http.ProblemDetail;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.multipart.MultipartException;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final MockHttpServletRequest request = new MockHttpServletRequest("PUT", "/api/me/devices");

    @Test
    void aUniqueViolationFromTwoRequestsRacingIsAConflictThatDoesNotQuoteTheDatabase() {
        DataIntegrityViolationException raced = new DataIntegrityViolationException("could not execute statement",
                new SQLException("duplicate key value violates unique constraint \"uq_users_email\" "
                        + "Detail: Key (lower(email))=(jan@example.com) already exists.", "23505"));

        ProblemDetail problem = handler.handleIntegrityViolation(raced, request);

        assertThat(problem.getStatus()).isEqualTo(409);
        assertThat(problem.getDetail()).doesNotContain("jan@example.com").doesNotContain("uq_users_email");
    }

    @Test
    void aTranslatedDuplicateKeyIsAConflictToo() {
        assertThat(handler.handleIntegrityViolation(new DuplicateKeyException("duplicate"), request).getStatus())
                .isEqualTo(409);
    }

    @Test
    void anyOtherIntegrityViolationIsABugAndStaysA500() {
        DataIntegrityViolationException bug = new DataIntegrityViolationException("could not execute statement",
                new SQLException("insert or update violates foreign key constraint", "23503"));

        assertThat(handler.handleIntegrityViolation(bug, request).getStatus())
                .as("a missing parent row or a null in a required column is our fault, not a retryable race")
                .isEqualTo(500);
    }

    @Test
    void aNulCharacterPostgresCannotStoreIsTheClientsMistake() {
        DataIntegrityViolationException nul = new DataIntegrityViolationException("could not execute statement",
                new SQLException("ERROR: invalid byte sequence for encoding \"UTF8\": 0x00", "22021"));

        ProblemDetail problem = handler.handleIntegrityViolation(nul, request);

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).doesNotContain("UTF8");
    }

    @Test
    void aWriteOverARowSomeoneElseJustChangedIsAConflictToRetry() {
        ProblemDetail problem = handler.handleStaleWrite(
                new ObjectOptimisticLockingFailureException("GroupInvitation", "7"), request);

        assertThat(problem.getStatus()).isEqualTo(409);
    }

    @Test
    void aMultipartBodyWithoutABoundaryIsABadRequest() {
        assertThat(handler.handleMalformedMultipart(new MultipartException("no multipart boundary was found"))
                .getStatus()).isEqualTo(400);
    }

    @Test
    void aQueryStringTomcatCannotParseIsABadRequest() {
        assertThat(handler.handleMalformedParameters(new InvalidParameterException("Invalid chunk [=] ignored"))
                .getStatus()).isEqualTo(400);
    }
}
