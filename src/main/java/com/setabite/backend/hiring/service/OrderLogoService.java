package com.setabite.backend.hiring.service;

import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.common.util.ImageProcessor;
import com.setabite.backend.filestorage.FileStorage;
import com.setabite.backend.filestorage.StorageTx;
import com.setabite.backend.hiring.dto.HiringDtos.ServiceView;
import com.setabite.backend.hiring.entity.OrderServiceItem;
import com.setabite.backend.hiring.entity.PlanOrder;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.ServiceType;
import com.setabite.backend.hiring.enums.WorkStatus;
import com.setabite.backend.hiring.repository.OrderServiceItemRepository;
import com.setabite.backend.hiring.repository.PlanOrderRepository;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.UUID;

/** DIAMOND website ke liye shop ka logo. */
@Service
@RequiredArgsConstructor
public class OrderLogoService {

    private final OrderServiceItemRepository services;
    private final PlanOrderRepository orders;
    private final ShopProfileRepository shops;
    private final OrderLifecycleService lifecycle;
    private final HiringMapper mapper;
    private final ImageProcessor images;
    private final FileStorage storage;

    @Transactional
    public ServiceView upload(UUID userId, UUID orderId, UUID serviceId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "FILE_REQUIRED", "Logo file chuno");
        }
        OrderServiceItem s = editable(userId, orderId, serviceId);
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "UPLOAD_FAILED", "Upload poora nahi hua, dobara try karo");
        }
        ImageProcessor.Processed logo = images.logo(bytes);
        String oldKey = s.getLogoFileKey();
        String newKey = "orders/" + orderId + "/logo-" + UUID.randomUUID() + ".png";
        storage.save(newKey, logo.data());
        StorageTx.deleteOnRollback(storage, newKey);
        s.setLogoFileKey(newKey);
        services.saveAndFlush(s);
        if (oldKey != null) {
            StorageTx.deleteAfterCommit(storage, oldKey);
        }
        return mapper.serviceView(s);
    }

    @Transactional
    public ServiceView delete(UUID userId, UUID orderId, UUID serviceId) {
        OrderServiceItem s = editable(userId, orderId, serviceId);
        String key = s.getLogoFileKey();
        if (key == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_LOGO", "Logo nahi hai");
        }
        s.setLogoFileKey(null);
        services.saveAndFlush(s);
        StorageTx.deleteAfterCommit(storage, key);
        return mapper.serviceView(s);
    }

    @Transactional(readOnly = true)
    public byte[] ownerLogo(UUID userId, UUID orderId, UUID serviceId) {
        PlanOrder o = orders.findById(orderId).orElseThrow(this::orderNotFound);
        requireOwner(userId, o);
        return read(orderId, serviceId);
    }

    @Transactional(readOnly = true)
    public byte[] adminLogo(UUID orderId, UUID serviceId) {
        return read(orderId, serviceId);
    }

    private byte[] read(UUID orderId, UUID serviceId) {
        OrderServiceItem s = find(orderId, serviceId);
        if (s.getLogoFileKey() == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "NO_LOGO", "Logo nahi hai");
        }
        return storage.read(s.getLogoFileKey());
    }

    /** Order row lock: do upload ek saath na chalein aur beech mein DONE na ho jaye. */
    private OrderServiceItem editable(UUID userId, UUID orderId, UUID serviceId) {
        PlanOrder o = lifecycle.lock(orderId);
        requireOwner(userId, o);
        if (o.getStatus() != OrderStatus.ACTIVE) {
            throw new ApiException(HttpStatus.CONFLICT, "ORDER_NOT_ACTIVE", "Ye plan abhi active nahi hai");
        }
        OrderServiceItem s = find(orderId, serviceId);
        if (s.getType() != ServiceType.WEBSITE) {
            throw new ApiException(HttpStatus.CONFLICT, "LOGO_NOT_APPLICABLE", "Logo sirf website ke liye hai");
        }
        if (s.getStatus() == WorkStatus.DONE) {
            throw new ApiException(HttpStatus.CONFLICT, "SERVICE_DONE",
                    "Website deliver ho chuki hai, ab logo nahi badal sakta");
        }
        return s;
    }

    private void requireOwner(UUID userId, PlanOrder o) {
        ShopProfile shop = shops.findByUserId(userId).orElseThrow(this::orderNotFound);
        if (!o.getShopId().equals(shop.getId())) {
            throw orderNotFound();
        }
    }

    private OrderServiceItem find(UUID orderId, UUID serviceId) {
        return services.findByIdAndOrderId(serviceId, orderId).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "SERVICE_NOT_FOUND", "Service nahi mili"));
    }

    private ApiException orderNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "Order nahi mila");
    }
}