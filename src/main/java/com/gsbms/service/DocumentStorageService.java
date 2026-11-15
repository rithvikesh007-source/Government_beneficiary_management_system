package com.gsbms.service;

import com.gsbms.entity.Document;
import com.gsbms.exception.ApiException;
import com.gsbms.repository.SystemSettingRepository;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

/**
 * Private document storage.
 *
 * <p>Files are written outside the classpath and the web root under the
 * configured upload directory. A stored name is a random UUID, so the original
 * filename never influences the path. Uploads are validated by extension,
 * declared content type, size and leading magic bytes before anything is
 * accepted. A SHA-256 digest is persisted with the metadata and re-checked when
 * the file is served, so silent on-disk corruption is detected.</p>
 */
@Service
public class DocumentStorageService {

    private static final Logger log = LoggerFactory.getLogger(DocumentStorageService.class);

    private static final String MAX_SIZE_SETTING = "documents.max.size.mb";
    private static final String ALLOWED_EXTENSIONS_SETTING = "documents.allowed.extensions";
    private static final long BYTES_PER_MB = 1024L * 1024L;

    private static final Map<String, String> EXTENSION_CONTENT_TYPES = Map.of(
            "pdf", "application/pdf",
            "jpg", "image/jpeg",
            "jpeg", "image/jpeg",
            "png", "image/png");

    private final SystemSettingRepository systemSettingRepository;
    private final Path uploadRoot;
    private final long defaultMaxSizeMb;
    private final Set<String> defaultExtensions;

    public DocumentStorageService(SystemSettingRepository systemSettingRepository,
                                  @Value("${app.upload-dir}") String uploadDir,
                                  @Value("${app.documents.max-size-mb:5}") long maxSizeMb,
                                  @Value("${app.documents.allowed-extensions:pdf,jpg,jpeg,png}")
                                  String allowedExtensions) {
        this.systemSettingRepository = systemSettingRepository;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
        this.defaultMaxSizeMb = maxSizeMb;
        this.defaultExtensions = parseExtensions(allowedExtensions);
        try {
            Files.createDirectories(uploadRoot);
        } catch (IOException ex) {
            throw new IllegalStateException(
                    "Unable to create the document upload directory " + uploadRoot, ex);
        }
    }

    /** Metadata for a file that has been written successfully. */
    public record StoredFile(String originalFilename, String storedFilename,
                             String storagePath, String contentType, long sizeBytes,
                             String sha256) {
    }

    /** A validated file prepared for streaming in an authorised response. */
    public record StoredContent(ByteArrayResource resource, String filename,
                                String contentType, long sizeBytes) {
    }

    /**
     * Validates and persists an upload for the supplied application. The caller
     * is responsible for authorisation and for rolling the file back through
     * {@link #deleteQuietly(String)} if the metadata transaction fails.
     */
    public StoredFile store(Long applicationId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("DOCUMENT_REQUIRED", "Choose a file to upload.");
        }

        long maxBytes = maxSizeBytes();
        if (file.getSize() > maxBytes) {
            throw tooLarge(maxBytes);
        }

        String originalFilename = sanitizeFilename(file.getOriginalFilename());
        String extension = extensionOf(originalFilename);
        Set<String> allowed = allowedExtensions();
        if (!allowed.contains(extension)) {
            throw ApiException.badRequest("DOCUMENT_TYPE_NOT_ALLOWED",
                    "Only " + describeExtensions(allowed) + " files are accepted.");
        }

        String contentType = EXTENSION_CONTENT_TYPES.get(extension);
        validateDeclaredContentType(file.getContentType(), contentType);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException ex) {
            log.warn("Unable to read an uploaded document: {}", ex.getMessage());
            throw readFailure();
        }
        if (bytes.length == 0) {
            throw ApiException.badRequest("DOCUMENT_REQUIRED", "The selected file is empty.");
        }
        if (bytes.length > maxBytes) {
            throw tooLarge(maxBytes);
        }
        if (!matchesMagicBytes(extension, bytes)) {
            throw ApiException.badRequest("DOCUMENT_CONTENT_INVALID",
                    "The file content does not match its extension. Upload a genuine "
                            + extension.toUpperCase(Locale.ROOT) + " file.");
        }

        String storedFilename = UUID.randomUUID().toString();
        String storagePath = "applications/" + applicationId + "/"
                + storedFilename + "." + extension;
        Path target = resolve(storagePath);
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, bytes, StandardOpenOption.CREATE_NEW);
        } catch (IOException ex) {
            log.error("Unable to store a document at {}", target, ex);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DOCUMENT_STORAGE_FAILED",
                    "The document could not be stored. Please try again.");
        }

        return new StoredFile(originalFilename, storedFilename, storagePath, contentType,
                bytes.length, sha256(bytes));
    }

    /** Loads a stored file, verifying its digest before it is served. */
    public StoredContent load(Document document) {
        Path path = resolve(document.getStoragePath());
        if (!Files.isRegularFile(path)) {
            throw ApiException.notFound("The stored document file is missing.");
        }
        byte[] bytes;
        try {
            bytes = Files.readAllBytes(path);
        } catch (IOException ex) {
            log.error("Unable to read the stored document {}", path, ex);
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DOCUMENT_READ_FAILED",
                    "The stored document could not be read.");
        }
        if (!sha256(bytes).equalsIgnoreCase(document.getSha256())) {
            log.warn("Document {} failed its SHA-256 integrity check", document.getId());
            throw ApiException.conflict("DOCUMENT_INTEGRITY_FAILED",
                    "The stored document failed its integrity check and cannot be served.");
        }
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return document.getOriginalFilename();
            }
        };
        return new StoredContent(resource, document.getOriginalFilename(),
                document.getContentType(), bytes.length);
    }

    /** Deletes a stored file without masking database transaction failures. */
    public void deleteQuietly(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        try {
            Files.deleteIfExists(resolve(storagePath));
        } catch (RuntimeException | IOException ex) {
            log.warn("Unable to remove orphaned document file {}: {}", storagePath,
                    ex.getMessage());
        }
    }

    /** Absolute, contained path for a stored relative path. */
    Path resolve(String storagePath) {
        Path path = uploadRoot.resolve(storagePath).normalize();
        if (!path.startsWith(uploadRoot)) {
            throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DOCUMENT_PATH_INVALID",
                    "The stored document path is invalid.");
        }
        return path;
    }

    /* ------------------------------------------------------------------ */
    /* Configuration                                                      */
    /* ------------------------------------------------------------------ */

    private long maxSizeBytes() {
        long megabytes = defaultMaxSizeMb;
        String configured = setting(MAX_SIZE_SETTING);
        if (configured != null) {
            try {
                megabytes = Long.parseLong(configured.trim());
            } catch (NumberFormatException ex) {
                log.warn("Ignoring invalid setting {}={}", MAX_SIZE_SETTING, configured);
            }
        }
        if (megabytes < 1) {
            megabytes = 1;
        }
        return megabytes * BYTES_PER_MB;
    }

    private Set<String> allowedExtensions() {
        Set<String> configured = parseExtensions(setting(ALLOWED_EXTENSIONS_SETTING));
        return configured.isEmpty() ? defaultExtensions : configured;
    }

    private String setting(String key) {
        return systemSettingRepository.findById(key)
                .map(setting -> setting.getSettingValue())
                .orElse(null);
    }

    private static Set<String> parseExtensions(String value) {
        Set<String> result = new LinkedHashSet<>();
        if (value == null) {
            return result;
        }
        for (String part : value.split(",")) {
            String extension = part.trim().toLowerCase(Locale.ROOT);
            if (!extension.isEmpty()) {
                result.add(extension);
            }
        }
        return result;
    }

    private static String describeExtensions(Set<String> extensions) {
        return extensions.stream()
                .map(extension -> extension.toUpperCase(Locale.ROOT))
                .reduce((left, right) -> left + ", " + right)
                .orElse("PDF, JPG or PNG");
    }

    /* ------------------------------------------------------------------ */
    /* Validation helpers                                                 */
    /* ------------------------------------------------------------------ */

    private static String sanitizeFilename(String originalFilename) {
        if (originalFilename == null || originalFilename.isBlank()) {
            return "document";
        }
        String name = originalFilename.replace('\\', '/');
        int separator = name.lastIndexOf('/');
        if (separator >= 0) {
            name = name.substring(separator + 1);
        }
        name = name.replaceAll("\\p{Cntrl}", "").trim();
        if (name.isBlank()) {
            name = "document";
        }
        if (name.length() > 255) {
            String suffix = "";
            int dot = name.lastIndexOf('.');
            if (dot > 0) {
                suffix = name.substring(dot);
            }
            int keep = Math.max(1, 255 - suffix.length());
            name = name.substring(0, keep) + suffix;
        }
        return name;
    }

    private static String extensionOf(String filename) {
        int dot = filename.lastIndexOf('.');
        if (dot < 0 || dot == filename.length() - 1) {
            throw ApiException.badRequest("DOCUMENT_TYPE_NOT_ALLOWED",
                    "The file must have a PDF, JPG, JPEG or PNG extension.");
        }
        return filename.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static void validateDeclaredContentType(String declared, String expected) {
        if (declared == null || declared.isBlank()) {
            return;
        }
        String normalised = declared.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (normalised.equals(expected)
                || normalised.equals("application/octet-stream")
                || (expected.equals("image/jpeg") && normalised.equals("image/jpg"))) {
            return;
        }
        throw ApiException.badRequest("DOCUMENT_TYPE_MISMATCH",
                "The declared file type does not match its extension.");
    }

    private static boolean matchesMagicBytes(String extension, byte[] bytes) {
        return switch (extension) {
            case "pdf" -> startsWith(bytes, new int[]{0x25, 0x50, 0x44, 0x46, 0x2D});
            case "jpg", "jpeg" -> bytes.length >= 3
                    && (bytes[0] & 0xFF) == 0xFF
                    && (bytes[1] & 0xFF) == 0xD8
                    && (bytes[2] & 0xFF) == 0xFF;
            case "png" -> startsWith(bytes,
                    new int[]{0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A});
            default -> false;
        };
    }

    private static boolean startsWith(byte[] bytes, int[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int index = 0; index < prefix.length; index++) {
            if ((bytes[index] & 0xFF) != prefix[index]) {
                return false;
            }
        }
        return true;
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }

    private static ApiException tooLarge(long maxBytes) {
        return ApiException.badRequest("DOCUMENT_TOO_LARGE",
                "The file exceeds the " + (maxBytes / BYTES_PER_MB)
                        + " MB limit for a single document.");
    }

    private static ApiException readFailure() {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "DOCUMENT_READ_FAILED",
                "The uploaded file could not be read. Please try again.");
    }
}
