package com.setabite.backend.influencer.controller;

import com.setabite.backend.influencer.dto.PhotoFile;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.time.Duration;

final class PhotoResponses {

    private PhotoResponses() {
    }

    static ResponseEntity<byte[]> privateImage(PhotoFile f) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType()))
                .cacheControl(CacheControl.noCache().cachePrivate()).body(f.data());
    }

    static ResponseEntity<byte[]> publicImage(PhotoFile f) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(f.contentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic()).body(f.data());
    }
}