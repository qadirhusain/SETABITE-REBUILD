package com.setabite.backend.shop.entity;

import com.setabite.backend.common.entity.BaseEntity;
import com.setabite.backend.shop.enums.ShopDocumentType;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
@Entity
@Table(name = "shop_documents")
public class ShopDocument extends BaseEntity {

    @Column(name = "shop_id", nullable = false, updatable = false)
    private UUID shopId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ShopDocumentType type;

    @Column(name = "document_number", length = 30)
    private String documentNumber;

    @Column(name = "file_key", nullable = false, length = 255)
    private String fileKey;

    @Column(name = "content_type", nullable = false, length = 50)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;
}