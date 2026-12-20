package com.setabite.backend.shop.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.Hashing;
import com.setabite.backend.common.util.ImageProcessor;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.shop.dto.ShopDtos.ShopProfileResponse;
import com.setabite.backend.shop.entity.ShopPhoto;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopPhotoSlot;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ShopPhotoService {

    private final ShopProfileRepository profiles;
    private final ShopPhotoRepository photos;
    private final ShopLifecycle lifecycle;
    private final ShopResponseAssembler assembler;
    private final ShopRankScoreService rankScore;
    private final FileStorage storage;
    private final ImageProcessor images;

    @Transactional
    public ShopProfileResponse upload(UUID userId, MultipartFile file, ShopPhotoSlot slot, boolean board) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Photo file chuno");
        }
        if (file.getSize() > ShopDocumentService.MAX_BYTES) {
            throw new ApiException(HttpStatus.valueOf(413), "FILE_TOO_LARGE", "File 5 MB se badi hai");
        }
        requireBoardSlot(slot, board);

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_FAILED", "Upload poora nahi hua, dobara try karo");
        }
        // bhaari kaam row lock se PEHLE
        ImageProcessor.ShopPhotoResult img = images.shopPhoto(bytes);
        String hash = Hashing.sha256Hex(bytes);

        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);
        if (photos.countByShopId(p.getId()) >= ShopReadiness.MAX_PHOTOS) {
            throw new ApiException(HttpStatus.CONFLICT, "PHOTO_LIMIT",
                    "Max " + ShopReadiness.MAX_PHOTOS + " photos hi jod sakte ho");
        }
        if (photos.existsByShopIdAndContentHash(p.getId(), hash)) {
            throw new ApiException(HttpStatus.CONFLICT, "PHOTO_DUPLICATE", "Yeh photo pehle se jodi hui hai");
        }

        boolean boardChanged = false;
        if (board) {
            boardChanged = demoteCurrentBoard(p.getId());
        }

        String base = "shops/" + userId + "/photos/" + UUID.randomUUID();
        String fullKey = base + ".jpg";
        String thumbKey = base + "-thumb.jpg";
        storage.save(fullKey, img.full());
        StorageTx.deleteOnRollback(storage, fullKey);
        storage.save(thumbKey, img.thumb());
        StorageTx.deleteOnRollback(storage, thumbKey);

        ShopPhoto photo = new ShopPhoto();
        photo.setShopId(p.getId());
        photo.setFileKey(fullKey);
        photo.setThumbKey(thumbKey);
        photo.setContentType("image/jpeg");
        photo.setSlot(slot);
        photo.setBoard(board);
        photo.setSortOrder(photos.maxSortOrder(p.getId()) + 1);
        photo.setContentHash(hash);
        photos.saveAndFlush(photo);

        if (boardChanged) {
            lifecycle.backToReview(p, "board photo badli");
            profiles.saveAndFlush(p);
        }
        rankScore.refresh(p);
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse delete(UUID userId, UUID photoId) {
        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);
        ShopPhoto photo = photos.findByIdAndShopId(photoId, p.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo nahi mili"));

        if (p.getStatus() == ShopStatus.VERIFIED) {
            if (photo.isBoard()) {
                throw new ApiException(HttpStatus.CONFLICT, "BOARD_PHOTO_PROTECTED",
                        "Board photo seedhe nahi hat sakti. Pehle doosri bahar ki photo ko board banao.");
            }
            if (photos.countByShopId(p.getId()) <= ShopReadiness.MIN_PHOTOS) {
                throw new ApiException(HttpStatus.CONFLICT, "MIN_PHOTOS",
                        "Kam se kam " + ShopReadiness.MIN_PHOTOS + " photos rehni chahiye. Pehle nayi photo jodo.");
            }
        }
        removePhoto(photo);
        rankScore.refresh(p);
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse setBoard(UUID userId, UUID photoId) {
        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);
        ShopPhoto photo = photos.findByIdAndShopId(photoId, p.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo nahi mili"));
        if (photo.isBoard()) {
            return assembler.owner(p);
        }
        requireBoardSlot(photo.getSlot(), true);
        boolean hadBoard = demoteCurrentBoard(p.getId());
        photo.setBoard(true);
        photos.saveAndFlush(photo);
        if (hadBoard) {
            lifecycle.backToReview(p, "board photo badli");
            profiles.saveAndFlush(p);
        }
        rankScore.refresh(p);
        return assembler.owner(p);
    }

    @Transactional
    public ShopProfileResponse reorder(UUID userId, List<UUID> ids) {
        ShopProfile p = lifecycle.load(userId, true);
        lifecycle.assertNotLocked(p);
        List<ShopPhoto> current = photos.findByShopIdOrderBySortOrderAscCreatedAtAsc(p.getId());
        if (ids.size() != current.size() || new HashSet<>(ids).size() != ids.size()
                || !new HashSet<>(ids).equals(current.stream().map(ShopPhoto::getId).collect(Collectors.toSet()))) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "INVALID_ORDER",
                    "List mein shop ki saari photos exactly ek-ek baar honi chahiye");
        }
        Map<UUID, ShopPhoto> byId = current.stream().collect(Collectors.toMap(ShopPhoto::getId, Function.identity()));
        for (int i = 0; i < ids.size(); i++) {
            byId.get(ids.get(i)).setSortOrder(i);
        }
        photos.flush();
        return assembler.owner(p);
    }

    @Transactional(readOnly = true)
    public PhotoFile ownerImage(UUID userId, UUID photoId, boolean thumb) {
        ShopProfile p = profiles.findByUserId(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo nahi mili"));
        return image(p.getId(), photoId, thumb);
    }

    PhotoFile image(UUID shopId, UUID photoId, boolean thumb) {
        ShopPhoto photo = photos.findByIdAndShopId(photoId, shopId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo nahi mili"));
        return new PhotoFile(storage.read(thumb ? photo.getThumbKey() : photo.getFileKey()), photo.getContentType());
    }

    void removePhoto(ShopPhoto photo) {
        String fullKey = photo.getFileKey();
        String thumbKey = photo.getThumbKey();
        photos.delete(photo);
        photos.flush();
        StorageTx.deleteAfterCommit(storage, fullKey);
        StorageTx.deleteAfterCommit(storage, thumbKey);
    }

    // ---------- helpers ----------

    private void requireBoardSlot(ShopPhotoSlot slot, boolean board) {
        if (board && slot != ShopPhotoSlot.OUTSIDE) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "BOARD_SLOT",
                    "Board photo 'OUTSIDE' (bahar) wali honi chahiye, jisme shop ka board saaf dikhe");
        }
    }

    private boolean demoteCurrentBoard(UUID shopId) {
        return photos.findByShopIdAndBoardTrue(shopId).map(b -> {
            b.setBoard(false);
            photos.saveAndFlush(b);
            return true;
        }).orElse(false);
    }
}