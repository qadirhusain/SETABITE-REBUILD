package com.setabite.backend.shop.controller;

import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.shop.service.ShopDocumentService.DocumentFile;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

final class PrivateFileResponses {

    private PrivateFileResponses() {
    }

    static ResponseEntity<byte[]> document(DocumentFile f) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(f.filename()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .header("Content-Security-Policy", "sandbox; default-src 'none'; img-src 'self' data:; style-src 'unsafe-inline'")
                .cacheControl(CacheControl.noStore())
                .body(f.data());
    }

    static ResponseEntity<byte[]> image(PhotoFile f) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(f.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noCache().cachePrivate())
                .body(f.data());
    }
}