package com.setabite.backend.shop.repository;

import com.setabite.backend.shop.entity.ShopDocument;
import com.setabite.backend.shop.enums.ShopDocumentType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ShopDocumentRepository extends JpaRepository<ShopDocument, UUID> {

    List<ShopDocument> findByShopIdOrderByCreatedAtAsc(UUID shopId);

    long countByShopId(UUID shopId);

    Optional<ShopDocument> findByShopIdAndType(UUID shopId, ShopDocumentType type);

    Optional<ShopDocument> findByIdAndShopId(UUID id, UUID shopId);

    long countByTypeAndDocumentNumberAndShopIdNot(ShopDocumentType type, String documentNumber, UUID shopId);
}