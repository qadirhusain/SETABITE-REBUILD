package com.setabite.backend.shop.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.ImageProcessor;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.shop.dto.ShopDtos.ShopProfileResponse;
import com.setabite.backend.shop.entity.ShopDocument;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopDocumentType;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopDocumentRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ShopDocumentService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    private static final Pattern ACTIVE_CONTENT =
            Pattern.compile("/(JavaScript|Launch|EmbeddedFile)|/JS(?![A-Za-z])");

    public record DocumentFile(byte[] data, String contentType, String filename) {
    }

    private final ShopProfileRepository profiles;
    private final ShopDocumentRepository documents;
    private final ShopLifecycle lifecycle;
    private final ShopResponseAssembler assembler;
    private final FileStorage storage;
    private final ImageProcessor images;

    @Transactional
    public ShopProfileResponse upload(UUID userId, ShopDocumentType type, MultipartFile file, String documentNumber) {
        byte[] bytes = readChecked(file);
        Detected detected = detect(bytes);
        String number = ShopValidators.documentNumber(documentNumber);
        if (type == ShopDocumentType.GST_CERTIFICATE && number != null && !ShopValidators.validGstin(number)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_GSTIN",
                    "GST certificate par jo GSTIN likha hai woh galat hai, dobara check karo");
        }

        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);

        String newKey = "shops/" + userId + "/docs/" + UUID.randomUUID() + "." + detected.extension();
        storage.save(newKey, bytes);
        StorageTx.deleteOnRollback(storage, newKey);

        ShopDocument existing = documents.findByShopIdAndType(p.getId(), type).orElse(null);
        boolean replaced = existing != null;
        ShopDocument d = replaced ? existing : new ShopDocument();
        String oldKey = replaced ? d.getFileKey() : null;
        d.setShopId(p.getId());
        d.setType(type);
        d.setDocumentNumber(number);
        d.setFileKey(newKey);
        d.setContentType(detected.contentType());
        d.setSizeBytes(bytes.length);
        documents.saveAndFlush(d);
        if (oldKey != null) {
            StorageTx.deleteAfterCommit(storage, oldKey);
        }
        if (replaced) {
            lifecycle.backToReview(p, "document badla");
            profiles.saveAndFlush(p);
        }
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse delete(UUID userId, UUID documentId) {
        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);
        ShopDocument d = documents.findByIdAndShopId(documentId, p.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document nahi mila"));
        if (p.getStatus() == ShopStatus.VERIFIED && documents.countByShopId(p.getId()) <= 1) {
            throw new ApiException(HttpStatus.CONFLICT, "MIN_DOCUMENTS",
                    "Kam se kam ek document rehna chahiye. Pehle naya document upload karo.");
        }
        String key = d.getFileKey();
        documents.delete(d);
        documents.flush();
        StorageTx.deleteAfterCommit(storage, key);
        if (lifecycle.backToReview(p, "document hataya")) {
            profiles.saveAndFlush(p);
        }
        return assembler.owner(p);
    }

    @Transactional(readOnly = true)
    public DocumentFile ownerFile(UUID userId, UUID documentId) {
        ShopProfile p = profiles.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document nahi mila"));
        return file(p.getId(), documentId);
    }

    DocumentFile file(UUID shopId, UUID documentId) {
        ShopDocument d = documents.findByIdAndShopId(documentId, shopId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "DOCUMENT_NOT_FOUND", "Document nahi mila"));
        String ext = d.getContentType().equals("application/pdf") ? "pdf"
                : d.getContentType().equals("image/png") ? "png" : "jpg";
        return new DocumentFile(storage.read(d.getFileKey()), d.getContentType(),
                d.getType().name().toLowerCase() + "." + ext);
    }

    // ---------- file checks ----------

    private record Detected(String contentType, String extension) {
    }

    private byte[] readChecked(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Document file chuno");
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(HttpStatus.valueOf(413), "FILE_TOO_LARGE", "File 5 MB se badi hai");
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_FAILED", "Upload poora nahi hua, dobara try karo");
        }
    }

    private Detected detect(byte[] b) {
        if (ImageProcessor.isHeic(b)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "HEIC_NOT_SUPPORTED",
                    "HEIC supported nahi hai, photo ko JPG mein badal kar upload karo");
        }
        if (ImageProcessor.isPdf(b)) {
            checkPdf(b);
            return new Detected("application/pdf", "pdf");
        }
        if (ImageProcessor.isJpeg(b)) {
            images.verifyDecodable(b);
            return new Detected("image/jpeg", "jpg");
        }
        if (ImageProcessor.isPng(b)) {
            images.verifyDecodable(b);
            return new Detected("image/png", "png");
        }
        throw new ApiException(HttpStatus.BAD_REQUEST, "UNSUPPORTED_DOCUMENT",
                "Sirf PDF, JPG ya PNG document upload karo");
    }

    private void checkPdf(byte[] b) {
        int tailStart = Math.max(0, b.length - 2048);
        String tail = new String(b, tailStart, b.length - tailStart, StandardCharsets.ISO_8859_1);
        if (!tail.contains("%%EOF")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRUPT_PDF",
                    "PDF adhoori ya kharab hai. Dobara upload karo");
        }
        String all = new String(b, StandardCharsets.ISO_8859_1);
        if (all.contains("/Encrypt")) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PDF_ENCRYPTED",
                    "Password-protected PDF nahi chalegi. Bina password wali PDF upload karo");
        }
        if (ACTIVE_CONTENT.matcher(all).find()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PDF_UNSAFE",
                    "Is PDF mein script ya attachment hai, isliye allowed nahi. Scan ya photo ki PDF banakar upload karo");
        }
    }
}