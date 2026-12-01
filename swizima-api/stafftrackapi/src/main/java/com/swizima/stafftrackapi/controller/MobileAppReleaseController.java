package com.swizima.stafftrackapi.controller;

import com.swizima.stafftrackapi.entity.MobileAppRelease;
import com.swizima.stafftrackapi.entity.enums.RecordStatus;
import com.swizima.stafftrackapi.exception.BusinessRuleException;
import com.swizima.stafftrackapi.exception.ResourceNotFoundException;
import com.swizima.stafftrackapi.repository.MobileAppReleaseRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/stafftrack/apk-releases")
@RequiredArgsConstructor
@Tag(name = "Mobile App APK Releases", description = "Upload Android APK packages, manage version metadata, publish/unpublish releases, and download APKs")
public class MobileAppReleaseController {

    private static final String APK_MIME_TYPE = "application/vnd.android.package-archive";
    private static final String DEFAULT_APP_NAME = "Staff Out-of-Office Tracker";
    private static final String FALLBACK_STORAGE_DIR = "/tmp/swizima-files/apk-releases";

    private final MobileAppReleaseRepository releaseRepository;

    @Value("${app.apk.storage-dir:/data/swizima-files/apk-releases}")
    private String configuredStorageDir;

    public record MobileAppReleaseDto(
            UUID id,
            String appName,
            String versionName,
            Integer versionCode,
            String originalFilename,
            long fileSizeBytes,
            String sha256Checksum,
            String releaseNotes,
            boolean published,
            String publishedAt,
            String uploadedBy,
            String downloadUrl,
            String createdAt,
            String updatedAt
    ) {
        public static MobileAppReleaseDto from(MobileAppRelease r) {
            String created = r.getCreatedAt() != null
                    ? r.getCreatedAt().toLocalDate().toString()
                    : LocalDate.now().toString();
            String updated = r.getUpdatedAt() != null
                    ? r.getUpdatedAt().toLocalDate().toString()
                    : created;
            String pubAt = r.getPublishedAt() != null
                    ? r.getPublishedAt().toLocalDate().toString()
                    : null;
            return new MobileAppReleaseDto(
                    r.getId(),
                    r.getAppName(),
                    r.getVersionName(),
                    r.getVersionCode(),
                    r.getOriginalFilename(),
                    r.getFileSizeBytes(),
                    r.getSha256Checksum(),
                    r.getReleaseNotes(),
                    r.isPublished(),
                    pubAt,
                    r.getUploadedBy(),
                    "/api/v1/stafftrack/apk-releases/" + r.getId() + "/download",
                    created,
                    updated
            );
        }
    }

    public record PublishStatusRequest(Boolean published) {
    }

    public record UpdateApkMetadataRequest(
            String appName,
            String versionName,
            Integer versionCode,
            String releaseNotes,
            Boolean published
    ) {
    }

    @GetMapping({"/all", ""})
    @Operation(summary = "List all uploaded APK releases (both published and unpublished)")
    public ResponseEntity<List<MobileAppReleaseDto>> getAllReleases() {
        List<MobileAppReleaseDto> list = releaseRepository
                .findAllByRecordStatusNotOrderByCreatedAtDesc(RecordStatus.DELETED)
                .stream()
                .map(MobileAppReleaseDto::from)
                .toList();
        return ResponseEntity.ok(list);
    }

    @GetMapping("/published")
    @Operation(summary = "List all currently published APK releases")
    public ResponseEntity<List<MobileAppReleaseDto>> getPublishedReleases() {
        List<MobileAppReleaseDto> list = releaseRepository
                .findAllByPublishedTrueAndRecordStatusNotOrderByPublishedAtDescCreatedAtDesc(RecordStatus.DELETED)
                .stream()
                .map(MobileAppReleaseDto::from)
                .toList();
        return ResponseEntity.ok(list);
    }

    @GetMapping("/latest")
    @Operation(summary = "Get metadata for the latest published APK release")
    public ResponseEntity<MobileAppReleaseDto> getLatestPublishedRelease() {
        MobileAppRelease latest = releaseRepository
                .findFirstByPublishedTrueAndRecordStatusNotOrderByPublishedAtDescCreatedAtDesc(RecordStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("No published APK release is currently available."));
        return ResponseEntity.ok(MobileAppReleaseDto.from(latest));
    }

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    @Operation(summary = "Upload a new Android APK file and capture release details")
    public ResponseEntity<MobileAppReleaseDto> uploadApk(
            @RequestPart("file") MultipartFile file,
            @RequestParam(value = "appName", required = false) String appName,
            @RequestParam("versionName") String versionName,
            @RequestParam(value = "versionCode", required = false) Integer versionCode,
            @RequestParam(value = "releaseNotes", required = false) String releaseNotes,
            @RequestParam(value = "publishImmediately", required = false, defaultValue = "false") boolean publishImmediately,
            @RequestParam(value = "uploadedBy", required = false) String uploadedBy
    ) {
        if (file == null || file.isEmpty()) {
            throw new BusinessRuleException("Please select a valid .apk file to upload.");
        }
        String rawFilename = file.getOriginalFilename() != null ? file.getOriginalFilename().trim() : "app-release.apk";
        String safeOriginalName = Paths.get(rawFilename).getFileName().toString();
        if (!safeOriginalName.toLowerCase(Locale.ROOT).endsWith(".apk")) {
            throw new BusinessRuleException("Uploaded file must be an Android package (.apk).");
        }
        if (versionName == null || versionName.isBlank()) {
            throw new BusinessRuleException("Version name (e.g. 1.0.0) is required.");
        }

        String cleanVersion = versionName.trim();
        String cleanAppName = appName != null && !appName.isBlank() ? appName.trim() : DEFAULT_APP_NAME;
        String sanitizedVersion = cleanVersion.replaceAll("[^A-Za-z0-9._\\-]+", "_");
        String storedFilename = String.format("stafftrack-%s-%s.apk",
                sanitizedVersion,
                UUID.randomUUID().toString().substring(0, 8));

        Path targetDir = resolveWritableStorageDir();
        Path targetFile = targetDir.resolve(storedFilename);

        String sha256;
        long bytesWritten = 0L;
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            try (InputStream in = new DigestInputStream(file.getInputStream(), digest);
                 OutputStream out = Files.newOutputStream(targetFile,
                         StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                    bytesWritten += read;
                }
            }
            sha256 = HexFormat.of().formatHex(digest.digest());
        } catch (Exception ex) {
            log.error("Failed to store uploaded APK '{}': {}", safeOriginalName, ex.getMessage(), ex);
            throw new BusinessRuleException("Failed to save APK file on server: " + ex.getMessage());
        }

        MobileAppRelease entity = MobileAppRelease.builder()
                .appName(cleanAppName)
                .versionName(cleanVersion)
                .versionCode(versionCode)
                .originalFilename(safeOriginalName)
                .storedFilename(storedFilename)
                .storagePath(targetFile.toAbsolutePath().toString())
                .contentType(APK_MIME_TYPE)
                .fileSizeBytes(bytesWritten > 0 ? bytesWritten : file.getSize())
                .sha256Checksum(sha256)
                .releaseNotes(releaseNotes != null && !releaseNotes.isBlank() ? releaseNotes.trim() : null)
                .published(publishImmediately)
                .publishedAt(publishImmediately ? LocalDateTime.now() : null)
                .uploadedBy(uploadedBy != null && !uploadedBy.isBlank() ? uploadedBy.trim() : "Administrator")
                .recordStatus(RecordStatus.ACTIVE)
                .build();

        MobileAppRelease saved = releaseRepository.save(entity);
        log.info("Uploaded APK release {} (v{}, {} bytes, published={}) -> {}",
                saved.getId(), saved.getVersionName(), saved.getFileSizeBytes(), saved.isPublished(), targetFile);
        return ResponseEntity.ok(MobileAppReleaseDto.from(saved));
    }

    @RequestMapping(value = "/{id}", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Update APK release metadata (version, release notes, app name, or published state)")
    public ResponseEntity<MobileAppReleaseDto> updateReleaseMetadata(
            @PathVariable UUID id,
            @RequestBody UpdateApkMetadataRequest request) {
        MobileAppRelease entity = findActiveRelease(id);
        if (request.appName() != null && !request.appName().isBlank()) {
            entity.setAppName(request.appName().trim());
        }
        if (request.versionName() != null && !request.versionName().isBlank()) {
            entity.setVersionName(request.versionName().trim());
        }
        if (request.versionCode() != null) {
            entity.setVersionCode(request.versionCode());
        }
        if (request.releaseNotes() != null) {
            entity.setReleaseNotes(request.releaseNotes().isBlank() ? null : request.releaseNotes().trim());
        }
        if (request.published() != null) {
            boolean pub = request.published();
            entity.setPublished(pub);
            entity.setPublishedAt(pub ? LocalDateTime.now() : null);
        }
        return ResponseEntity.ok(MobileAppReleaseDto.from(releaseRepository.save(entity)));
    }

    @RequestMapping(value = "/{id}/publish", method = {RequestMethod.PUT, RequestMethod.PATCH})
    @Transactional
    @Operation(summary = "Publish or unpublish an APK release")
    public ResponseEntity<MobileAppReleaseDto> updatePublishStatus(
            @PathVariable UUID id,
            @RequestBody(required = false) Map<String, Object> body) {
        MobileAppRelease entity = findActiveRelease(id);
        boolean nextPublished = body != null && body.containsKey("published")
                ? Boolean.parseBoolean(String.valueOf(body.get("published")))
                : !entity.isPublished();
        entity.setPublished(nextPublished);
        entity.setPublishedAt(nextPublished ? LocalDateTime.now() : null);
        MobileAppRelease saved = releaseRepository.save(entity);
        log.info("APK release {} (v{}) publish state updated to {}",
                saved.getId(), saved.getVersionName(), saved.isPublished());
        return ResponseEntity.ok(MobileAppReleaseDto.from(saved));
    }

    @GetMapping("/{id}/download")
    @Operation(summary = "Download a specific APK release binary")
    public ResponseEntity<Resource> downloadApk(@PathVariable UUID id) {
        MobileAppRelease entity = findActiveRelease(id);
        return buildFileDownloadResponse(entity);
    }

    @GetMapping("/latest/download")
    @Operation(summary = "Download the latest published APK binary")
    public ResponseEntity<Resource> downloadLatestPublishedApk() {
        MobileAppRelease latest = releaseRepository
                .findFirstByPublishedTrueAndRecordStatusNotOrderByPublishedAtDescCreatedAtDesc(RecordStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("No published APK release is currently available for download."));
        return buildFileDownloadResponse(latest);
    }

    @DeleteMapping("/{id}")
    @Transactional
    @Operation(summary = "Delete an APK release and remove its stored binary")
    public ResponseEntity<Void> deleteRelease(@PathVariable UUID id) {
        MobileAppRelease entity = findActiveRelease(id);
        entity.setPublished(false);
        entity.setRecordStatus(RecordStatus.DELETED);
        releaseRepository.save(entity);

        if (entity.getStoragePath() != null && !entity.getStoragePath().isBlank()) {
            try {
                Files.deleteIfExists(Paths.get(entity.getStoragePath()));
            } catch (Exception ex) {
                log.debug("Could not delete APK binary {}: {}", entity.getStoragePath(), ex.getMessage());
            }
        }
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<Resource> buildFileDownloadResponse(MobileAppRelease entity) {
        Path path = Paths.get(entity.getStoragePath());
        if (!Files.exists(path) || !Files.isReadable(path)) {
            throw new ResourceNotFoundException("APK file '" + entity.getOriginalFilename() + "' was not found on server storage.");
        }
        Resource resource = new FileSystemResource(path);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(entity.getOriginalFilename(), StandardCharsets.UTF_8)
                .build();

        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(APK_MIME_TYPE))
                .contentLength(entity.getFileSizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }

    private MobileAppRelease findActiveRelease(UUID id) {
        return releaseRepository.findByIdAndRecordStatusNot(id, RecordStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("APK release with id '" + id + "' not found."));
    }

    private Path resolveWritableStorageDir() {
        String candidate = configuredStorageDir != null && !configuredStorageDir.isBlank()
                ? configuredStorageDir.trim()
                : FALLBACK_STORAGE_DIR;
        try {
            Path dir = Paths.get(candidate);
            Files.createDirectories(dir);
            if (Files.isWritable(dir)) {
                return dir;
            }
        } catch (Exception ex) {
            log.debug("Primary APK storage dir '{}' unavailable ({}), using fallback '{}'",
                    candidate, ex.getMessage(), FALLBACK_STORAGE_DIR);
        }
        try {
            Path fallback = Paths.get(FALLBACK_STORAGE_DIR);
            Files.createDirectories(fallback);
            return fallback;
        } catch (Exception ex) {
            throw new BusinessRuleException("Unable to initialize APK storage directory: " + ex.getMessage());
        }
    }
}
