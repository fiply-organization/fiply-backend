package com.fiply.football.internal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Entity
@Table(name = "media_files")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class MediaFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "source_url", nullable = false, updatable = false)
    private String sourceUrl;

    @Column(name = "path", nullable = false)
    private String path;

    @Column(name = "content_type", nullable = false)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private Integer sizeBytes;

    @Column(name = "sha256", nullable = false)
    private String sha256;

    @Column(name = "fetched_at", nullable = false)
    private OffsetDateTime fetchedAt;

    public static MediaFile of(String sourceUrl, String path, String contentType, int sizeBytes, String sha256,
                               OffsetDateTime fetchedAt) {
        MediaFile file = new MediaFile();
        file.sourceUrl = sourceUrl;
        file.path = path;
        file.contentType = contentType;
        file.sizeBytes = sizeBytes;
        file.sha256 = sha256;
        file.fetchedAt = fetchedAt;
        return file;
    }
}
