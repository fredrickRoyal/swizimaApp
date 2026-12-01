package com.swizima.stafftrackapi.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.time.LocalDateTime;

@Entity
@Table(name = "mobile_app_releases", indexes = {
        @Index(name = "idx_apk_published", columnList = "published"),
        @Index(name = "idx_apk_version_name", columnList = "version_name")
})
@Getter
@Setter
@NoArgsConstructor
@SuperBuilder
public class MobileAppRelease extends ParentEntity {

    @Column(name = "app_name", nullable = false, length = 150)
    private String appName;

    @Column(name = "version_name", nullable = false, length = 60)
    private String versionName;

    @Column(name = "version_code")
    private Integer versionCode;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "stored_filename", nullable = false, length = 255)
    private String storedFilename;

    @Column(name = "storage_path", nullable = false, length = 500)
    private String storagePath;

    @Column(name = "content_type", length = 120)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    @Column(name = "sha256_checksum", length = 80)
    private String sha256Checksum;

    @Column(name = "release_notes", columnDefinition = "TEXT")
    private String releaseNotes;

    @Column(name = "published", nullable = false)
    private boolean published;

    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    @Column(name = "uploaded_by", length = 180)
    private String uploadedBy;
}

