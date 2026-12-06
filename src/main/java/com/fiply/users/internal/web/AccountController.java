package com.fiply.users.internal.web;

import com.fiply.users.Avatar;
import com.fiply.users.internal.AccountExportService;
import com.fiply.users.internal.AccountUpdateService;
import com.fiply.users.internal.AccountView;
import com.fiply.users.internal.IdentityLinkResult;
import com.fiply.users.internal.IdentityLinkService;
import com.fiply.users.internal.web.dto.ChangeEmailStartRequest;
import com.fiply.users.internal.web.dto.ChangeEmailVerifyRequest;
import com.fiply.users.internal.web.dto.ChangeLoginRequest;
import com.fiply.users.internal.web.dto.ConfirmCurrentEmailRequest;
import com.fiply.users.internal.web.dto.DeleteAccountRequest;
import com.fiply.users.internal.web.dto.IdentityLinkResponse;
import com.fiply.users.internal.web.dto.LinkIdentityRequest;
import com.fiply.users.internal.web.dto.TokenResponse;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Account", description = "The signed-in player's own account: nickname and sign-in address. "
        + "Reading it from here rather than from the access token matters, because the token keeps the old "
        + "values until it is refreshed.")
@RestController
@RequestMapping("/api/me/account")
@RequiredArgsConstructor
class AccountController {

    private final AccountUpdateService accountUpdateService;
    private final AccountExportService accountExportService;
    private final IdentityLinkService identityLinkService;
    private final RefreshCookie refreshCookie;

    @Operation(summary = "My account")
    @GetMapping
    AccountView account() {
        return accountUpdateService.currentAccount();
    }

    @Operation(summary = "Change my nickname",
            description = "Nicknames are public, so a taken one is reported as such, whatever its capitals. "
                    + "Saving the nickname the player already has changes nothing and still succeeds. A nickname "
                    + "can be changed once every 30 days. Onboarding does not count: neither the first nickname "
                    + "chosen in place of the generated one, nor corrections made while the account is under 24 "
                    + "hours old and has no avatar yet.")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "Nickname is already taken, or it was changed less "
                    + "than 30 days ago: then \"reason\" is LOGIN_CHANGE_TOO_SOON and \"changeableFrom\" says when"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping("/login")
    AccountView changeLogin(@Valid @RequestBody ChangeLoginRequest body) {
        return accountUpdateService.changeLogin(body.login());
    }

    @Operation(summary = "Email me a link to everything held about me",
            description = "Sends a download link to the address on the account instead of answering with the "
                    + "data, so a stolen session cannot carry the whole account away. The link serves one "
                    + "JSON file for app.account.export.link-ttl (48 hours by default), and can be opened as "
                    + "often as needed within that time. One link per hour: asking again sooner answers 429 "
                    + "with Retry-After. Each part of the product contributes its own section, so nothing is "
                    + "copied or guessed at from outside the module that owns it: the account and profile, "
                    + "predictions with their points and statistics, groups, friends, rank with its history, "
                    + "achievements, and notification settings with devices.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Link sent to the address on the account"),
            @ApiResponse(responseCode = "429", description = "A link was sent less than an hour ago"),
            @ApiResponse(responseCode = "503", description = AuthController.MAIL_UNAVAILABLE)
    })
    @PostMapping("/export")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void requestExport() {
        accountExportService.requestLink();
    }

    @Operation(summary = "Choose the language of emails from this server",
            description = "Only affects mail the server sends, which today is the sign-in code and the "
                    + "email-change confirmation. Everything the app itself shows is the app's business.")
    @ApiResponses({
            @ApiResponse(responseCode = "422", description = "Unsupported language"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PutMapping("/language")
    AccountView changeLanguage(@Valid @RequestBody ChangeLanguageRequest body) {
        return accountUpdateService.changeLanguage(body.language());
    }

    @Operation(summary = "Save my avatar",
            description = "The avatar is a set of parts the app draws itself, so the body is the id of each "
                    + "chosen part and there is nothing to upload. The ids are stored as sent, without checking "
                    + "them against the app's catalogue; every field is required and at most 32 characters. "
                    + "Allowed while the nickname is still the generated one, so onboarding can save it right "
                    + "after the nickname step.")
    @ApiResponse(responseCode = "400", description = "A part is missing, blank or longer than 32 characters")
    @PutMapping("/avatar")
    AccountView changeAvatar(@Valid @RequestBody Avatar body) {
        return accountUpdateService.changeAvatar(body);
    }

    @Operation(summary = "Step 1: request a code confirming the address already on the account",
            description = "Changing the address starts by proving the current one still belongs to the player, "
                    + "so a stolen session cannot walk the address away. The code goes to the address on the "
                    + "account, which the client does not have to send. Only accounts that sign in by email "
                    + "can do this at all: an account that also signs in through Apple or Google is fine, one that "
                    + "signs in only through them gets PROVIDER_OWNS_EMAIL. Changing the address leaves those "
                    + "sign-ins working.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Code sent to the current address"),
            @ApiResponse(responseCode = "409",
                    description = "This account signs in through a provider that owns the address; "
                            + "\"reason\" is PROVIDER_OWNS_EMAIL"),
            @ApiResponse(responseCode = "429", description = "Too many codes asked for this address"),
            @ApiResponse(responseCode = "503", description = AuthController.MAIL_UNAVAILABLE)
    })
    @PostMapping("/email/current/start")
    @ResponseStatus(HttpStatus.OK)
    void startCurrentEmailCheck() {
        accountUpdateService.startCurrentEmailCheck();
    }

    @Operation(summary = "Step 2: confirm the address already on the account",
            description = "Unlocks the two steps below for 30 minutes by default (app.auth.email-change-ttl). "
                    + "Until this "
                    + "succeeds they answer 409 with \"reason\": CURRENT_EMAIL_NOT_CONFIRMED, so the client "
                    + "cannot skip a step by calling them directly.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Current address confirmed"),
            @ApiResponse(responseCode = "401", description = "Code is invalid, expired or too many attempts"),
            @ApiResponse(responseCode = "409",
                    description = "This account signs in through a provider that owns the address; "
                            + "\"reason\" is PROVIDER_OWNS_EMAIL")
    })
    @PostMapping("/email/current/verify")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirmCurrentEmail(@Valid @RequestBody ConfirmCurrentEmailRequest body) {
        accountUpdateService.confirmCurrentEmail(body.code());
    }

    @Operation(summary = "Step 3: request a code confirming the new email address",
            description = "The code goes to the new address, since that is the one being proven. Responds 200 "
                    + "whether or not the address is free, so the endpoint cannot be used to discover who has "
                    + "an account here. Requires step 2 to have succeeded.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Request accepted"),
            @ApiResponse(responseCode = "409",
                    description = "Address already on this account, or \"reason\" says which step is missing: "
                            + "CURRENT_EMAIL_NOT_CONFIRMED or PROVIDER_OWNS_EMAIL"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "503", description = AuthController.MAIL_UNAVAILABLE)
    })
    @PostMapping("/email/start")
    @ResponseStatus(HttpStatus.OK)
    void startEmailChange(@Valid @RequestBody ChangeEmailStartRequest body) {
        accountUpdateService.startEmailChange(body.email());
    }

    @Operation(summary = "Step 4: confirm the new email address",
            description = "On success the address becomes the one the account signs in with, the old one stops "
                    + "working immediately, and the confirmation from step 2 is spent. Every other device is "
                    + "signed out; the one that made the change stays signed in.")
    @ApiResponses({
            @ApiResponse(responseCode = "401", description = "Code is invalid, expired or too many attempts"),
            @ApiResponse(responseCode = "409",
                    description = "Address was taken in the meantime, or \"reason\" says which step is missing: "
                            + "CURRENT_EMAIL_NOT_CONFIRMED or PROVIDER_OWNS_EMAIL"),
            @ApiResponse(responseCode = "400", description = "Validation failed")
    })
    @PostMapping("/email/verify")
    AccountView verifyEmailChange(@Valid @RequestBody ChangeEmailVerifyRequest body) {
        return accountUpdateService.confirmEmailChange(body.email(), body.code());
    }

    @Operation(summary = "Add an Apple or Google sign-in to my account",
            description = "Fixes the second account an Apple private relay address creates: the relay address "
                    + "matches nothing, so signing in with Apple made a fresh account. Linking needs no matching "
                    + "address, the id_token alone proves the sign-in belongs to this player. A sign-in nobody "
                    + "uses yet is simply added. A sign-in that already has an account of its own merges the two: "
                    + "one account stays, gets every Apple and Google sign-in of the other, and the other is "
                    + "deleted exactly like DELETE /api/me/account, with everything in it. Which one stays is "
                    + "\"keep\"; without it the server keeps the one with predictions or groups. An email "
                    + "sign-in never moves, because it is the address of its own account. Linking a sign-in that "
                    + "is already on this account changes nothing and succeeds.")
    @Parameter(in = ParameterIn.HEADER, name = RefreshCookie.TRANSPORT_HEADER,
            description = "Set to \"cookie\" to receive the refresh token of a switched account as an HttpOnly "
                    + "cookie")
    @ApiResponses({
            @ApiResponse(responseCode = "409", description = "\"reason\" is BOTH_ACCOUNTS_IN_USE when both "
                    + "accounts have predictions or groups and \"keep\" was left out, or GROUPS_TO_HAND_OVER "
                    + "with \"groups\" when the account to delete runs groups with other people in them"),
            @ApiResponse(responseCode = "403", description = "\"reason\" is ACCOUNT_SUSPENDED when the "
                    + "sign-in belongs to a suspended account: a suspension is not escaped by merging the account "
                    + "away"),
            @ApiResponse(responseCode = "401", description = "\"reason\" is ACCOUNT_DELETED when this account "
                    + "was deleted: the access token outlived the deletion, so the session is over"),
            @ApiResponse(responseCode = "422", description = "The id_token could not be verified, or the "
                    + "provider is EMAIL"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "502", description = "Apple or Google could not be reached to check "
                    + "the token; nothing was changed")
    })
    @PostMapping("/identities")
    IdentityLinkResponse linkIdentity(@Valid @RequestBody LinkIdentityRequest body,
                                      HttpServletRequest request,
                                      HttpServletResponse response) {
        IdentityLinkResult result = identityLinkService.link(body.provider(), body.idToken(), body.keep());
        if (result.switchedTo() == null) {
            return new IdentityLinkResponse(result.account(), null);
        }
        if (!refreshCookie.wanted(request) && !refreshCookie.present(request)) {
            return new IdentityLinkResponse(result.account(), TokenResponse.from(result.switchedTo(), false));
        }
        response.addHeader(HttpHeaders.SET_COOKIE, refreshCookie.issue(result.switchedTo().refreshToken()).toString());
        return new IdentityLinkResponse(result.account(), TokenResponse.inCookie(result.switchedTo(), false));
    }

    @Operation(summary = "Delete my account",
            description = "Anonymises the account, revokes every refresh token and unregisters every push "
                    + "device, so no sign-out call is needed after it. The player leaves every ranking at once "
                    + "(global, friends, every group standing, finished ones included, and the rank ladder), so "
                    + "everybody below moves up; their bets stay only as counts behind other players' match "
                    + "statistics. A player running a "
                    + "group with other people in it hands each such group over first; until then the answer is "
                    + "409 listing those groups. A group the player is alone in goes with the account. The typed "
                    + "confirmation from the screen is a client-side guard; the API asks for an explicit flag "
                    + "instead, because the app is localised and a Polish word would stop matching the moment "
                    + "somebody switches language.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Account deleted"),
            @ApiResponse(responseCode = "400", description = "Deletion was not confirmed"),
            @ApiResponse(responseCode = "409", description = "The player runs groups with other people in them; "
                    + "\"reason\" is GROUPS_TO_HAND_OVER and \"groups\" lists them")
    })
    @DeleteMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void deleteAccount(@Valid @RequestBody DeleteAccountRequest body) {
        accountUpdateService.deleteAccount();
    }
}
