package com.typer.users.internal.web;

import com.typer.users.internal.AccountExport;
import com.typer.users.internal.AccountExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@Tag(name = "Account", description = "The signed-in player's own account: nickname and sign-in address. "
        + "Reading it from here rather than from the access token matters, because the token keeps the old "
        + "values until it is refreshed.")
@RestController
@RequestMapping("/api/account-export")
@RequiredArgsConstructor
@SecurityRequirements
class AccountExportDownloadController {

    private static final String FILE_NAME = "account-export.json";

    private final AccountExportService accountExportService;

    @Operation(summary = "Download my data from the emailed link",
            description = "Opened from the link in the export email, usually in a browser, so it takes no "
                    + "token: the link itself is the permission. It works as often as needed until it "
                    + "expires, and answers with the file as an attachment.")
    @ApiResponse(responseCode = "404", description = "The link expired or was never issued")
    @GetMapping("/{token}")
    ResponseEntity<AccountExport> download(@Parameter(description = "Token from the email") @PathVariable String token) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(FILE_NAME).build().toString())
                .body(accountExportService.download(token));
    }
}
