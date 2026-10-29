package com.fiply.petitions.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "petition_signatures")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PetitionSignature {

    @Id
    @Column(nullable = false, updatable = false)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private String petition;

    @Column(nullable = false, updatable = false)
    private String email;

    @Column(name = "display_name", nullable = false)
    private String displayName;

    @Column(nullable = false)
    private String country;

    private String city;

    @Column(nullable = false)
    private String language;

    @Column(name = "marketing_consent", nullable = false)
    private boolean marketingConsent;

    @Column(name = "consent_version", nullable = false)
    private String consentVersion;

    @Column(name = "token_hash", nullable = false)
    private String tokenHash;

    @Column(name = "signed_at", nullable = false)
    private OffsetDateTime signedAt;

    @Column(name = "confirmation_sent_at", nullable = false)
    private OffsetDateTime confirmationSentAt;

    @Column(name = "confirmed_at")
    private OffsetDateTime confirmedAt;

    public PetitionSignature(String petition, String email, Signer signer, String consentVersion, String tokenHash,
                             OffsetDateTime now) {
        this.id = UUID.randomUUID();
        this.petition = petition;
        this.email = email;
        this.displayName = signer.displayName();
        this.country = signer.country();
        this.city = signer.city();
        this.language = signer.language();
        this.marketingConsent = signer.marketingConsent();
        this.consentVersion = consentVersion;
        this.tokenHash = tokenHash;
        this.signedAt = now;
        this.confirmationSentAt = now;
    }

    public boolean isConfirmed() {
        return confirmedAt != null;
    }

    public void confirm(OffsetDateTime now) {
        if (confirmedAt == null) {
            confirmedAt = now;
        }
    }

    public record Signer(String displayName, String country, String city, String language, boolean marketingConsent) {
    }
}
