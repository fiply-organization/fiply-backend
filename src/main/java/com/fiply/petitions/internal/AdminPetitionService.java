package com.fiply.petitions.internal;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.RequiredArgsConstructor;
import org.jspecify.annotations.Nullable;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
public class AdminPetitionService {

    private static final int MAX_PAGE = 500;
    private static final String COLUMNS = "email, display_name, country, city, language, marketing_consent, "
            + "consent_version, signed_at, confirmed_at";

    private final JdbcTemplate jdbcTemplate;

    @Transactional(readOnly = true)
    public List<Summary> summaries() {
        return Stream.of(Petition.values())
                .map(petition -> jdbcTemplate.queryForObject("""
                                select count(*) filter (where confirmed_at is not null) as confirmed,
                                       count(*) filter (where confirmed_at is null) as unconfirmed,
                                       count(*) filter (where confirmed_at is not null and marketing_consent)
                                           as marketing
                                from petition_signatures where petition = ?
                                """,
                        (row, index) -> new Summary(petition.slug(), row.getLong("confirmed"),
                                row.getLong("unconfirmed"), row.getLong("marketing")),
                        petition.slug()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Page signatures(String slug, int offset, int limit) {
        String petition = petition(slug);
        long total = Objects.requireNonNull(jdbcTemplate.queryForObject(
                "select count(*) from petition_signatures where petition = ? and confirmed_at is not null",
                Long.class, petition));
        return new Page(total, jdbcTemplate.query("select " + COLUMNS + " from petition_signatures "
                        + "where petition = ? and confirmed_at is not null order by confirmed_at desc, id "
                        + "offset ? limit ?",
                (row, index) -> new Signature(row.getString("email"), row.getString("display_name"),
                        row.getString("country"), row.getString("city"), row.getString("language"),
                        row.getBoolean("marketing_consent"), row.getString("consent_version"),
                        row.getObject("signed_at", OffsetDateTime.class),
                        row.getObject("confirmed_at", OffsetDateTime.class)),
                petition, Math.max(offset, 0), Math.clamp(limit, 1, MAX_PAGE)));
    }

    @Transactional(readOnly = true)
    public String csv(String slug) {
        String petition = petition(slug);
        String header = "email,display_name,country,city,language,marketing_consent,consent_version,signed_at,"
                + "confirmed_at";
        List<String> lines = jdbcTemplate.query("select " + COLUMNS + " from petition_signatures "
                        + "where petition = ? and confirmed_at is not null order by confirmed_at, id",
                (row, index) -> Stream.of(row.getString("email"), row.getString("display_name"),
                                row.getString("country"), row.getString("city"), row.getString("language"),
                                String.valueOf(row.getBoolean("marketing_consent")), row.getString("consent_version"),
                                String.valueOf(row.getObject("signed_at", OffsetDateTime.class)),
                                String.valueOf(row.getObject("confirmed_at", OffsetDateTime.class)))
                        .map(AdminPetitionService::cell)
                        .collect(Collectors.joining(",")),
                petition);
        return Stream.concat(Stream.of(header), lines.stream()).collect(Collectors.joining("\r\n", "", "\r\n"));
    }

    private static String cell(String value) {
        if (value == null) {
            return "";
        }
        String safe = !value.isEmpty() && "=+-@".indexOf(value.charAt(0)) >= 0 ? "'" + value : value;
        return "\"" + safe.replace("\"", "\"\"") + "\"";
    }

    private static String petition(String slug) {
        return Petition.bySlug(slug).orElseThrow(() -> new UnknownPetitionException()).slug();
    }

    @Schema(name = "AdminPetitionSummary", description = "One petition's signatures in numbers.")
    public record Summary(
            String slug,
            @Schema(description = "Confirmed signatures, the number the public counter shows") long confirmed,
            @Schema(description = "Signatures still waiting for their e-mail confirmation") long unconfirmed,
            @Schema(description = "Confirmed signers who agreed to hear from Fiply") long marketingConsent
    ) {
    }

    @Schema(name = "AdminPetitionSignaturePage", description = "One page of a petition's confirmed signatures.")
    public record Page(@Schema(description = "All confirmed signatures, not only this page") long total,
                       List<Signature> signatures) {
    }

    @Schema(name = "AdminPetitionSignature", description = "A confirmed signature, as the signer gave it.")
    public record Signature(
            String email,
            @Schema(description = "Name shown with the signature") String displayName,
            @Schema(description = "ISO 3166-1 alpha-2 country code") String country,
            @Nullable String city,
            String language,
            boolean marketingConsent,
            @Schema(description = "Which consent text the signer agreed to") String consentVersion,
            OffsetDateTime signedAt,
            OffsetDateTime confirmedAt
    ) {
    }
}
