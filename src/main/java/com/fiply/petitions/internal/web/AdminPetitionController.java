package com.fiply.petitions.internal.web;

import com.fiply.petitions.internal.AdminPetitionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.util.List;

@Tag(name = "Admin", description = "Back-office endpoints; ADMIN role only.")
@RestController
@RequiredArgsConstructor
class AdminPetitionController {

    private final AdminPetitionService petitionService;
    private final AdminActions adminActions;

    @Operation(summary = "Petitions in numbers", description = "Every petition, confirmed and waiting signatures.")
    @ApiResponse(responseCode = "403", description = "The caller is not an admin")
    @GetMapping("/api/admin/petitions")
    List<AdminPetitionService.Summary> petitions() {
        return petitionService.summaries();
    }

    @Operation(summary = "A petition's confirmed signatures",
            description = "Newest confirmation first. Unconfirmed signatures are left out: they are not counted "
                    + "and go after their confirmation window.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such petition")
    })
    @GetMapping("/api/admin/petitions/{slug}/signatures")
    AdminPetitionService.Page signatures(
            @Parameter(description = "Petition slug", example = "lewandowski-2020") @PathVariable String slug,
            @Parameter(description = "How many to skip") @RequestParam(defaultValue = "0") int offset,
            @Parameter(description = "How many to return, 1..500") @RequestParam(defaultValue = "100") int limit) {
        return petitionService.signatures(slug, offset, limit);
    }

    @Operation(summary = "Download a petition's confirmed signatures as CSV",
            description = "UTF-8, comma-separated, every cell quoted, oldest confirmation first. A cell starting "
                    + "with =, +, - or @ gets a leading apostrophe so a spreadsheet does not run it as a formula. "
                    + "marketing_consent tells who may be written to.")
    @ApiResponses({
            @ApiResponse(responseCode = "403", description = "The caller is not an admin"),
            @ApiResponse(responseCode = "404", description = "No such petition")
    })
    @GetMapping("/api/admin/petitions/{slug}/signatures.csv")
    ResponseEntity<String> csv(
            @Parameter(description = "Petition slug", example = "lewandowski-2020") @PathVariable String slug) {
        String body = petitionService.csv(slug);
        adminActions.record("EXPORT_PETITION_SIGNATURES", "PETITION", slug, null);
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(slug + "-signatures.csv").build().toString())
                .body(body);
    }
}
