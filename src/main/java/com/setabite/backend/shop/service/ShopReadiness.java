package com.setabite.backend.shop.service;

import com.setabite.backend.shop.entity.ShopDocument;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopDocumentType;
import com.setabite.backend.shop.repository.ShopDocumentRepository;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
@RequiredArgsConstructor
class ShopReadiness {

    static final int MIN_PHOTOS = 3;
    static final int MAX_PHOTOS = 8;

    private final ShopDocumentRepository documents;
    private final ShopPhotoRepository photos;

    List<String> missing(ShopProfile p) {
        List<String> missing = new ArrayList<>();
        if (blank(p.getShopName())) missing.add("shop ka naam");
        if (blank(p.getOwnerName())) missing.add("owner ka naam");
        if (blank(p.getCategory())) missing.add("category");
        if (blank(p.getAddress())) missing.add("address");
        if (blank(p.getState()) || blank(p.getCity())) missing.add("state aur city");
        if (blank(p.getPincode())) missing.add("pincode");

        List<ShopDocument> docs = documents.findByShopIdOrderByCreatedAtAsc(p.getId());
        if (docs.isEmpty()) {
            missing.add("kam se kam ek business document");
        }
        docs.stream().filter(d -> d.getType() == ShopDocumentType.GST_CERTIFICATE).findFirst().ifPresent(d -> {
            if (p.getGstin() != null && d.getDocumentNumber() != null && !p.getGstin().equals(d.getDocumentNumber())) {
                missing.add("GSTIN aur GST certificate ka number ek jaisa karo");
            }
        });

        long photoCount = photos.countByShopId(p.getId());
        if (photoCount < MIN_PHOTOS) {
            missing.add("kam se kam " + MIN_PHOTOS + " shop photos (abhi " + photoCount + ")");
        }
        if (photoCount > MAX_PHOTOS) {
            missing.add("max " + MAX_PHOTOS + " photos (abhi " + photoCount + ")");
        }
        if (photos.countByShopIdAndBoardTrue(p.getId()) != 1) {
            missing.add("exactly ek board photo (shop ke naam wale board ki bahar se photo)");
        }
        return missing;
    }

    private boolean blank(String s) {
        return s == null || s.isBlank();
    }
}