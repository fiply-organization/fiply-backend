package com.fiply.users.internal.web;

import com.fiply.users.internal.AdminAccountService;
import com.fiply.users.internal.AdminUserPage;
import com.fiply.users.internal.AdminUserService;
import com.fiply.users.internal.AdminUserStats;
import com.fiply.users.internal.AdminUserView;
import com.fiply.users.internal.port.CurrentUserPort;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only, granted by hand in the database.")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Slf4j
class AdminUserController {

    private final AdminUserService adminUserService;
    private final AdminAccountService adminAccountService;
    private final CurrentUserPort currentUserPort;

    @Operation(summary = "Search accounts",
            description = "Newest first, deleted accounts left out. The query matches part of the e-mail or the "
                    + "name, case aside, or a whole account id; without one every account is listed.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/users")
    AdminUserPage users(
            @Parameter(description = "Part of an e-mail or a name, or a whole account id")
            @RequestParam(required = false) String query,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..200") @RequestParam(defaultValue = "50") int limit) {
        return adminUserService.search(query, offset, limit);
    }

    @Operation(summary = "One account",
            description = "Deleted accounts too, anonymised. Every read is logged with who looked at whom.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account")
    })
    @GetMapping("/users/{userId}")
    AdminUserView user(@Parameter(description = "Account id") @PathVariable UUID userId) {
        log.info("Admin {} opened account {}", currentUserPort.currentUserId(), userId);
        return adminUserService.detail(userId);
    }

    @Operation(summary = "Suspend an account",
            description = "Until an admin reinstates it. Every session ends at once: signing in and refreshing get "
                    + "403 with \"reason\" ACCOUNT_SUSPENDED, and so does any call with an access token already "
                    + "issued. The player stays visible in groups and rankings and keeps their data. Suspending "
                    + "again only replaces the reason.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "\"reason\" OWN_ACCOUNT, ADMIN_ACCOUNT or "
                    + "ACCOUNT_DELETED")
    })
    @PutMapping("/users/{userId}/suspension")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void suspend(@Parameter(description = "Account id") @PathVariable UUID userId,
                 @Valid @RequestBody SuspendRequest request) {
        adminAccountService.suspend(userId, request.reason());
    }

    @Operation(summary = "Reinstate a suspended account", description = "The player signs in again as before.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "\"reason\" OWN_ACCOUNT, ADMIN_ACCOUNT or "
                    + "ACCOUNT_DELETED")
    })
    @DeleteMapping("/users/{userId}/suspension")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reinstate(@Parameter(description = "Account id") @PathVariable UUID userId) {
        adminAccountService.reinstate(userId);
    }

    @Operation(summary = "Delete an account",
            description = "The same erasure as the player's own deletion: personal data goes from every module "
                    + "and the account is anonymised. Groups the player owns pass to their longest-standing "
                    + "member, or go when nobody else is in them. No e-mail is sent. Cannot be undone.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "\"reason\" OWN_ACCOUNT, ADMIN_ACCOUNT or "
                    + "ACCOUNT_DELETED")
    })
    @DeleteMapping("/users/{userId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@Parameter(description = "Account id") @PathVariable UUID userId) {
        adminAccountService.delete(userId);
    }

    @Operation(summary = "Accounts in numbers")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/stats/users")
    AdminUserStats stats() {
        return adminUserService.stats();
    }

    @Schema(description = "Why an account is suspended.")
    record SuspendRequest(
            @Schema(description = "Optional, seen only in the back office; at most 500 characters")
            @Size(max = 500, message = "reason is at most 500 characters")
            String reason
    ) {
    }
}
