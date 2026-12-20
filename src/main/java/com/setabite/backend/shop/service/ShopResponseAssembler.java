package com.setabite.backend.shop.service;

import com.setabite.backend.shop.dto.ShopDtos.DocumentResponse;
import com.setabite.backend.shop.dto.ShopDtos.PhotoResponse;
import com.setabite.backend.shop.dto.ShopDtos.ShopProfileResponse;
import com.setabite.backend.shop.entity.ShopDocument;
import com.setabite.backend.shop.entity.ShopPhoto;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopDocumentRepository;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@RequiredArgsConstructor
class ShopResponseAssembler {

    private final ShopDocumentRepository documents;
    private final ShopPhotoRepository photos;
    private final ShopReadiness readiness;

    ShopProfileResponse owner(ShopProfile p) {
        boolean editable = p.getStatus() != ShopStatus.PENDING;
        return new ShopProfileResponse(p.getId(), p.getStatus(), p.getShopName(), p.getOwnerName(), p.getCategory(),
                p.getAddress(), p.getState(), p.getCity(), p.getPincode(), p.getGstin(), p.getGoogleMapsUrl(),
                p.getReviewNote(), p.getSubmittedAt(), p.getReviewedAt(), p.getVersion(), editable,
                p.getStatus() == ShopStatus.VERIFIED,
                documentList(p, "/api/shop/documents/", "/file"), photoList(p, "/api/shop/photos/", "/image"),
                editable && p.getStatus() != ShopStatus.VERIFIED ? readiness.missing(p) : List.of());
    }

    List<DocumentResponse> documentList(ShopProfile p, String prefix, String suffix) {
        return documents.findByShopIdOrderByCreatedAtAsc(p.getId()).stream().map(d -> doc(d, prefix, suffix)).toList();
    }

    List<PhotoResponse> photoList(ShopProfile p, String prefix, String suffix) {
        return photos.findByShopIdOrderBySortOrderAscCreatedAtAsc(p.getId()).stream()
                .map(x -> photo(x, prefix, suffix)).toList();
    }

    private DocumentResponse doc(ShopDocument d, String prefix, String suffix) {
        return new DocumentResponse(d.getId(), d.getType(), d.getDocumentNumber(), d.getContentType(),
                d.getSizeBytes(), d.getCreatedAt(), prefix + d.getId() + suffix);
    }

    private PhotoResponse photo(ShopPhoto x, String prefix, String suffix) {
        String url = prefix + x.getId() + suffix;
        return new PhotoResponse(x.getId(), x.getSlot(), x.isBoard(), x.getSortOrder(), url, url + "?thumb=true");
    }
}