package com.setabite.backend.shop.controller;

import com.setabite.backend.shop.dto.ShopDtos.ReorderPhotosRequest;
import com.setabite.backend.shop.dto.ShopDtos.ShopProfileResponse;
import com.setabite.backend.shop.dto.ShopDtos.UpdateShopRequest;
import com.setabite.backend.shop.enums.ShopDocumentType;
import com.setabite.backend.shop.enums.ShopPhotoSlot;
import com.setabite.backend.shop.service.ShopDocumentService;
import com.setabite.backend.shop.service.ShopPhotoService;
import com.setabite.backend.shop.service.ShopProfileService;
import com.setabite.backend.security.AuthUser;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/shop")
@RequiredArgsConstructor
public class ShopController {

    private final ShopProfileService profileService;
    private final ShopDocumentService documentService;
    private final ShopPhotoService photoService;

    @GetMapping("/profile")
    public ShopProfileResponse get(@AuthenticationPrincipal AuthUser user) {
        return profileService.get(user.id());
    }

    @PutMapping("/profile")
    public ShopProfileResponse update(@AuthenticationPrincipal AuthUser user,
                                      @Valid @RequestBody UpdateShopRequest request) {
        return profileService.update(user.id(), request);
    }

    @PostMapping("/profile/submit")
    public ShopProfileResponse submit(@AuthenticationPrincipal AuthUser user) {
        return profileService.submit(user.id());
    }

    @PostMapping("/profile/withdraw")
    public ShopProfileResponse withdraw(@AuthenticationPrincipal AuthUser user) {
        return profileService.withdraw(user.id());
    }

    @GetMapping("/categories")
    public List<String> categories() {
        return profileService.categories();
    }

    // ---------- documents ----------

    @PutMapping(value = "/documents/{type}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ShopProfileResponse uploadDocument(@AuthenticationPrincipal AuthUser user,
                                              @PathVariable ShopDocumentType type,
                                              @RequestParam("file") MultipartFile file,
                                              @RequestParam(value = "documentNumber", required = false)
                                              String documentNumber) {
        return documentService.upload(user.id(), type, file, documentNumber);
    }

    @DeleteMapping("/documents/{id}")
    public ShopProfileResponse deleteDocument(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return documentService.delete(user.id(), id);
    }

    @GetMapping("/documents/{id}/file")
    public ResponseEntity<byte[]> documentFile(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return PrivateFileResponses.document(documentService.ownerFile(user.id(), id));
    }

    // ---------- photos ----------

    @PostMapping(value = "/photos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ShopProfileResponse uploadPhoto(@AuthenticationPrincipal AuthUser user,
                                           @RequestParam("file") MultipartFile file,
                                           @RequestParam("slot") ShopPhotoSlot slot,
                                           @RequestParam(value = "board", defaultValue = "false") boolean board) {
        return photoService.upload(user.id(), file, slot, board);
    }

    @DeleteMapping("/photos/{id}")
    public ShopProfileResponse deletePhoto(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return photoService.delete(user.id(), id);
    }

    @PutMapping("/photos/{id}/board")
    public ShopProfileResponse setBoard(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id) {
        return photoService.setBoard(user.id(), id);
    }

    @PutMapping("/photos/order")
    public ShopProfileResponse reorder(@AuthenticationPrincipal AuthUser user,
                                       @Valid @RequestBody ReorderPhotosRequest request) {
        return photoService.reorder(user.id(), request.photoIds());
    }

    @GetMapping("/photos/{id}/image")
    public ResponseEntity<byte[]> photoImage(@AuthenticationPrincipal AuthUser user, @PathVariable UUID id,
                                             @RequestParam(value = "thumb", defaultValue = "false") boolean thumb) {
        return PrivateFileResponses.image(photoService.ownerImage(user.id(), id, thumb));
    }
}