package com.fiply.petitions.internal.web;

import com.fiply.petitions.internal.PetitionService;
import com.fiply.petitions.internal.domain.PetitionSignature;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@SecurityRequirements
@Tag(name = "Petitions", description = "Fan petitions on the public website: a signature counter and signing "
        + "with an email confirmation (double opt-in). Signers are not Fiply accounts.")
@RestController
@RequiredArgsConstructor
class PetitionController {

    private final PetitionService petitionService;

    @Operation(summary = "Count a petition's signatures",
            description = "Only confirmed signatures count, from every language of the page together.")
    @ApiResponse(responseCode = "404", description = "No such petition")
    @GetMapping("/api/petitions/{petition}")
    PetitionView petition(@PathVariable String petition) {
        return new PetitionView(petition, petitionService.count(petition));
    }

    @Operation(summary = "Sign a petition",
            description = "Always answers 202 the same way, whether or not the address has signed already, so it "
                    + "says nothing about who signed. A new signature gets an email with a link to confirm it "
                    + "(?confirm=) and one to withdraw it (?withdraw=), both pointing at the petition page in the "
                    + "signer's language. Until it is confirmed it is not counted, and once the link expires it is "
                    + "deleted. Signing again before confirming sends a fresh link, at most one every ten minutes, "
                    + "and replaces the details given. A confirmed signature is left as it is.")
    @ApiResponses({
            @ApiResponse(responseCode = "202", description = "Received; a confirmation email may follow"),
            @ApiResponse(responseCode = "400", description = "Validation failed, an unknown country code, or "
                    + "the Turnstile check failed or its token is missing"),
            @ApiResponse(responseCode = "404", description = "No such petition"),
            @ApiResponse(responseCode = "429", description = "Too many signatures site-wide right now, or from "
                    + "this network; Retry-After says when to try again"),
            @ApiResponse(responseCode = "503", description = "The mail queue is full; try again in a moment")
    })
    @PostMapping("/api/petition-signatures")
    @ResponseStatus(HttpStatus.ACCEPTED)
    void sign(@Valid @RequestBody SignRequest body) {
        petitionService.sign(body.petition(), body.email(), new PetitionSignature.Signer(body.name(),
                body.country(), body.city(), body.language(), body.marketingConsent()), body.captchaToken());
    }

    @Operation(summary = "Confirm a signature",
            description = "Takes the token from the confirm link of the email. Confirming twice is fine.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The signature counts"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Invalid or expired link")
    })
    @PostMapping("/api/petition-signatures/confirm")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void confirm(@Valid @RequestBody LinkTokenRequest body) {
        petitionService.confirm(body.token());
    }

    @Operation(summary = "Withdraw a signature",
            description = "Takes the token from the withdraw link of the email and deletes the signature with "
                    + "everything it holds, confirmed or not.")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "The signature is gone"),
            @ApiResponse(responseCode = "400", description = "Validation failed"),
            @ApiResponse(responseCode = "404", description = "Invalid link, or the signature is already withdrawn")
    })
    @PostMapping("/api/petition-signatures/withdraw")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdraw(@Valid @RequestBody LinkTokenRequest body) {
        petitionService.withdraw(body.token());
    }
}
