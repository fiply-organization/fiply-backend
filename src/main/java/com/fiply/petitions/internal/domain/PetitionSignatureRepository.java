package com.fiply.petitions.internal.domain;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

public interface PetitionSignatureRepository extends JpaRepository<PetitionSignature, UUID> {

    Optional<PetitionSignature> findByPetitionAndEmail(String petition, String email);

    Optional<PetitionSignature> findByTokenHash(String tokenHash);

    long countByPetitionAndConfirmedAtIsNotNull(String petition);

    @Modifying
    @Query("""
            update PetitionSignature s
            set s.displayName = :displayName, s.country = :country, s.city = :city, s.language = :language,
                s.marketingConsent = :marketingConsent, s.consentVersion = :consentVersion,
                s.tokenHash = :tokenHash, s.signedAt = :now, s.confirmationSentAt = :now
            where s.id = :id and s.confirmedAt is null and s.confirmationSentAt < :sentBefore
            """)
    int resendIfDue(@Param("id") UUID id,
                    @Param("displayName") String displayName,
                    @Param("country") String country,
                    @Param("city") String city,
                    @Param("language") String language,
                    @Param("marketingConsent") boolean marketingConsent,
                    @Param("consentVersion") String consentVersion,
                    @Param("tokenHash") String tokenHash,
                    @Param("now") OffsetDateTime now,
                    @Param("sentBefore") OffsetDateTime sentBefore);

    @Modifying
    @Query("delete from PetitionSignature s where s.confirmedAt is null and s.confirmationSentAt < :sentBefore")
    int deleteUnconfirmedSentBefore(@Param("sentBefore") OffsetDateTime sentBefore);
}
