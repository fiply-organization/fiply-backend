package com.fiply.users.internal.web;

import com.fiply.shared.StatsGrain;
import com.fiply.users.internal.AdminAccountService;
import com.fiply.users.internal.AdminRoleService;
import com.fiply.users.internal.AdminUserFilter;
import com.fiply.users.internal.AdminUserPage;
import com.fiply.users.internal.AdminUserReturns;
import com.fiply.users.internal.AdminUserReturnsService;
import com.fiply.users.internal.AdminUserSeries;
import com.fiply.users.internal.AdminUserService;
import com.fiply.users.internal.AdminUserSort;
import com.fiply.users.internal.AdminUserStats;
import com.fiply.users.internal.AdminUserView;
import com.fiply.users.internal.domain.ClientKind;
import com.fiply.users.internal.domain.UserGlobalRole;
import com.fiply.users.internal.domain.UserStatus;
import com.fiply.users.internal.identity.EmailAddress;
import com.fiply.users.internal.port.CurrentUserPort;
import com.fiply.users.internal.web.dto.ChangeLoginRequest;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequestMapping("/api/admin")
@RequiredArgsConstructor
@Slf4j
class AdminUserController {

    private final AdminUserService adminUserService;
    private final AdminUserReturnsService adminUserReturnsService;
    private final AdminAccountService adminAccountService;
    private final AdminRoleService adminRoleService;
    private final CurrentUserPort currentUserPort;

    @Operation(summary = "Search accounts",
            description = "Newest first unless sorted otherwise, deleted accounts left out unless status asks for "
                    + "them. The query matches part of the e-mail or the name, case aside, or a whole account id; "
                    + "without one every account is listed. Filters add up.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A filter, the sort or the direction has an unknown value"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/users")
    AdminUserPage users(
            @Parameter(description = "Part of an e-mail or a name, or a whole account id")
            @RequestParam(required = false) String query,
            @Parameter(description = "Only accounts in this state; DELETED lists the anonymised ones")
            @RequestParam(required = false) UserStatus status,
            @Parameter(description = "Only accounts with this role") @RequestParam(required = false)
            UserGlobalRole role,
            @Parameter(description = "Only accounts last seen on this client") @RequestParam(required = false)
            ClientKind client,
            @Parameter(description = "true: only accounts that chose a name; false: only those that did not")
            @RequestParam(required = false) Boolean named,
            @Parameter(description = "What to order by; accounts without the value come last")
            @RequestParam(defaultValue = "CREATED") AdminUserSort sort,
            @Parameter(description = "ASC or DESC; without it NAME goes from A, the others from the newest or "
                    + "the highest") @RequestParam(required = false) Sort.Direction direction,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..200") @RequestParam(defaultValue = "50") int limit) {
        return adminUserService.search(
                new AdminUserFilter(query, status, role, client, named, sort, direction), offset, limit);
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
            description = "Until an admin reinstates it, or until \"until\" when given, after which it is "
                    + "reinstated on its own within five minutes. Every session ends at once: signing in and refreshing get "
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
        adminAccountService.suspend(userId, request.reason(), request.until());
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

    @Operation(summary = "Change a player's nickname",
            description = "For a nickname that breaks the rules. The same characters and the same uniqueness, "
                    + "capitals aside, as the player's own change, but without the 30-day wait, and it does not "
                    + "start one: the player can pick another name at once. A still generated nickname stays "
                    + "counted as not chosen, so the player is asked to choose one as before.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "The nickname is taken, or \"reason\" OWN_ACCOUNT, "
                    + "ADMIN_ACCOUNT or ACCOUNT_DELETED")
    })
    @PutMapping("/users/{userId}/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void rename(@Parameter(description = "Account id") @PathVariable UUID userId,
                @Valid @RequestBody ChangeLoginRequest request) {
        adminAccountService.rename(userId, request.login());
    }

    @Operation(summary = "Sign a player out everywhere",
            description = "Ends every session without suspending the account, for a phone that was lost or an "
                    + "account that looks taken over: the next refresh gets 401 and the player signs in again. An "
                    + "access token already issued keeps working until it expires, at most its short lifetime.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "\"reason\" OWN_ACCOUNT, ADMIN_ACCOUNT or "
                    + "ACCOUNT_DELETED")
    })
    @PostMapping("/users/{userId}/sign-out")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void signOut(@Parameter(description = "Account id") @PathVariable UUID userId) {
        adminAccountService.signOut(userId);
    }

    @Operation(summary = "Change a player's sign-in address",
            description = "For a player who lost their mailbox. Confirmed with the code from POST "
                    + "/api/admin/role-changes/code, sent to the calling admin's own address, so a stolen admin "
                    + "session alone cannot take an account over. The old and the new address both get an e-mail "
                    + "about it and every session of the player ends. Only for accounts that sign in with e-mail "
                    + "codes: an Apple or Google account's address belongs to its provider.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing or malformed address or code"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "Another account uses the address; \"reason\" "
                    + "PROVIDER_OWNS_EMAIL, INVALID_CODE, OWN_ACCOUNT, ADMIN_ACCOUNT or ACCOUNT_DELETED")
    })
    @PutMapping("/users/{userId}/email")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeEmail(@Parameter(description = "Account id") @PathVariable UUID userId,
                     @Valid @RequestBody EmailChangeRequest request) {
        adminAccountService.changeEmail(userId, request.email(), request.code());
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

    @Operation(summary = "Send a role-change code to the calling admin",
            description = "A 6-digit code goes to the calling admin's own address. Changing anybody's role or "
                    + "sign-in address needs it, "
                    + "so a stolen admin session alone cannot make or unmake an admin. A new code replaces the old one.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "429", description = "Too many codes asked for; see Retry-After")
    })
    @PostMapping("/role-changes/code")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void sendRoleCode() {
        adminRoleService.sendCode();
    }

    @Operation(summary = "Grant or take away the admin role",
            description = "Confirmed with the code from POST /api/admin/role-changes/code. The account gets an e-mail "
                    + "about the change. A new admin gets the role in their token at the next sign-in or refresh; "
                    + "a removed one loses the admin endpoints at once. Setting the role the account already has "
                    + "only uses up the code.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "Missing role or code"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such account"),
            @ApiResponse(responseCode = "409", description = "\"reason\" INVALID_CODE (wrong or expired code), "
                    + "OWN_ACCOUNT, ACCOUNT_DELETED, ACCOUNT_SUSPENDED (a suspended account cannot become an admin) "
                    + "or REVIEW_ACCOUNT (the store review account cannot become an admin)")
    })
    @PutMapping("/users/{userId}/role")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void changeRole(@Parameter(description = "Account id") @PathVariable UUID userId,
                    @Valid @RequestBody ChangeRoleRequest request) {
        adminRoleService.change(userId, request.role(), request.code());
    }

    @Operation(summary = "Accounts in numbers")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/stats/users")
    AdminUserStats stats() {
        return adminUserService.stats();
    }

    @Operation(summary = "Accounts over a range of days",
            description = "Sign-ups per day between from and to, both included, counted in the site's display zone, "
                    + "and how the accounts split today. Without from the range is the last 30 days; to never lies "
                    + "past today, and a range longer than 731 days keeps its last 731.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD or grain is not DAY or HOUR"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/stats/users/series")
    AdminUserSeries series(
            @Parameter(description = "First day", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @Parameter(description = "DAY or HOUR; HOUR splits a range of up to seven days into hours and "
                    + "falls back to DAY for a longer one", example = "HOUR")
            @RequestParam(defaultValue = "DAY") StatsGrain grain) {
        return adminUserService.series(from, to, grain);
    }

    @Operation(summary = "Accounts that came back",
            description = "Of the accounts created between from and to, both included, how many were last seen 1, 7 "
                    + "and 30 days after sign-up or later. An account counts only once it is that old. Deleted "
                    + "accounts count, demo ones do not. Visits are recorded since 2026-11-07, so for accounts "
                    + "created earlier the numbers are too low. Without from the range is the last 30 days, which "
                    + "leaves almost nobody for the 30-day entry: ask for a longer one.")
    @ApiResponses({
            @ApiResponse(responseCode = "400", description = "A date is not YYYY-MM-DD"),
            @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    })
    @GetMapping("/stats/users/returns")
    AdminUserReturns returns(
            @Parameter(description = "First day", example = "2026-11-01")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @Parameter(description = "Last day", example = "2026-11-30")
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return adminUserReturnsService.returns(from, to);
    }

    @Schema(description = "The role to set, confirmed with the calling admin's code.")
    record ChangeRoleRequest(
            @Schema(description = "USER or ADMIN") @NotNull(message = "role is required") UserGlobalRole role,
            @Schema(description = "The 6-digit code from POST /api/admin/role-changes/code", example = "123456")
            @NotBlank(message = "code is required") String code
    ) {
    }

    @Schema(name = "AdminEmailChangeRequest", description = "A player's new sign-in address and the admin's code.")
    record EmailChangeRequest(
            @Schema(description = "The new address; normalised the way sign-in normalises it",
                    example = "player@example.com")
            @NotBlank(message = "email is required")
            @Email(message = "email must be a valid address")
            String email,
            @Schema(description = "The code from POST /api/admin/role-changes/code", example = "123456")
            @NotBlank(message = "code is required")
            String code
    ) {
        EmailChangeRequest {
            email = EmailAddress.normalize(email);
        }
    }

    @Schema(description = "Why an account is suspended.")
    record SuspendRequest(
            @Schema(description = "Optional, seen only in the back office; at most 500 characters")
            @Size(max = 500, message = "reason is at most 500 characters")
            String reason,
            @Schema(description = "When the suspension ends on its own; left out, it lasts until reinstated. Must "
                    + "lie in the future", example = "2027-01-15T12:00:00+01:00")
            @Nullable OffsetDateTime until
    ) {
    }
}
