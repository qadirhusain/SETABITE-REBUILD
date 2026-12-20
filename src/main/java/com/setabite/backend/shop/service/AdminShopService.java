package com.setabite.backend.shop.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.influencer.dto.PhotoFile;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.NotificationService;
import com.setabite.backend.shop.dto.ShopDtos.*;
import com.setabite.backend.shop.entity.ShopDocument;
import com.setabite.backend.shop.entity.ShopPhoto;
import com.setabite.backend.shop.entity.ShopProfile;
import com.setabite.backend.shop.entity.ShopReviewHistory;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.shop.repository.ShopDocumentRepository;
import com.setabite.backend.shop.repository.ShopPhotoRepository;
import com.setabite.backend.shop.repository.ShopProfileRepository;
import com.setabite.backend.shop.repository.ShopReviewHistoryRepository;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AdminShopService {

    private final ShopProfileRepository profiles;
    private final ShopDocumentRepository documents;
    private final ShopPhotoRepository photos;
    private final ShopReviewHistoryRepository history;
    private final UserRepository userRepository;
    private final ShopReadiness readiness;
    private final ShopResponseAssembler assembler;
    private final ShopRankScoreService rankScore;
    private final ShopDocumentService documentService;
    private final ShopPhotoService photoService;
    private final NotificationService notifications;
    private final AuditService audit;

    @Transactional(readOnly = true)
    public PageResponse<AdminSummary> list(ShopStatus status, int page, int size) {
        int safeSize = Math.clamp(size, 1, 100);
        Sort sort = status == ShopStatus.PENDING ? Sort.by("submittedAt").ascending() : Sort.by("updatedAt").descending();
        PageRequest pageable = PageRequest.of(Math.max(page, 0), safeSize, sort);
        Page<ShopProfile> result = status == null ? profiles.findAll(pageable) : profiles.findByStatus(status, pageable);

        Map<UUID, User> users = userRepository.findAllById(
                        result.getContent().stream().map(ShopProfile::getUserId).toList())
                .stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return PageResponse.of(result, result.getContent().stream()
                .map(p -> summary(p, users.get(p.getUserId()))).toList());
    }

    @Transactional(readOnly = true)
    public AdminDetail detail(UUID id) {
        ShopProfile p = find(id);
        User user = userRepository.findById(p.getUserId()).orElse(null);
        List<AdminHistoryEntry> historyList = history.findByShopIdOrderByCreatedAtDesc(id).stream()
                .map(h -> new AdminHistoryEntry(h.getAdminId(), h.getFromStatus(), h.getToStatus(), h.getNote(),
                        h.getCreatedAt())).toList();
        String base = "/api/admin/shops/" + id;
        return new AdminDetail(summary(p, user), user == null ? null : user.getPhone(), p.getOwnerName(),
                p.getAddress(), p.getPincode(), p.getGstin(), p.getGoogleMapsUrl(), p.getReviewNote(),
                assembler.documentList(p, base + "/documents/", ""), assembler.photoList(p, base + "/photos/", ""),
                historyList, flags(p), p.getStatus() == ShopStatus.PENDING ? readiness.missing(p) : List.of());
    }

    @Transactional(readOnly = true)
    public ShopDocumentService.DocumentFile document(UUID id, UUID documentId) {
        find(id);
        return documentService.file(id, documentId);
    }

    @Transactional(readOnly = true)
    public PhotoFile photo(UUID id, UUID photoId, boolean thumb) {
        find(id);
        return photoService.image(id, photoId, thumb);
    }

    @Transactional
    public MessageResponse approve(UUID adminId, UUID id, AdminApproveRequest r) {
        ShopProfile p = lockAndCheck(id, r.version());

        User user = userRepository.findById(p.getUserId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        if (user.isDisabled()) {
            throw new ApiException(HttpStatus.CONFLICT, "USER_DISABLED", "Disabled user ko approve nahi kar sakte");
        }
        List<String> missing = readiness.missing(p);
        if (!missing.isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "SHOP_INCOMPLETE",
                    "Approve nahi ho sakta, yeh adhoora hai: " + String.join(", ", missing));
        }
        Instant now = Instant.now();
        if (p.getFirstVerifiedAt() == null) p.setFirstVerifiedAt(now);
        transition(p, adminId, ShopStatus.VERIFIED, null);
        p.setRankScore(rankScore.computeFor(p, now));
        profiles.saveAndFlush(p);

        audit.log(adminId, "SHOP_APPROVED", "SHOP", p.getId(), "status=PENDING", "status=VERIFIED");
        notifications.notify(p.getUserId(), NotificationType.SHOP_VERIFIED,
                "Badhai ho! Aapki shop verify ho gayi. Ab aap plan kharid sakte ho aur influencers hire kar sakte ho.",
                ShopLifecycle.LINK, null, "Shop verify ho gayi");
        return new MessageResponse("Shop verify ho gayi");
    }

    @Transactional
    public MessageResponse requestChanges(UUID adminId, UUID id, AdminDecisionRequest r) {
        ShopProfile p = lockAndCheck(id, r.version());
        String note = r.note().trim();
        transition(p, adminId, ShopStatus.CHANGES_REQUESTED, note);
        profiles.saveAndFlush(p);
        audit.log(adminId, "SHOP_CHANGES_REQUESTED", "SHOP", p.getId(), "status=PENDING",
                "status=CHANGES_REQUESTED, note=" + note);
        notifications.notify(p.getUserId(), NotificationType.SHOP_CHANGES_REQUESTED,
                "Aapki shop verification mein changes chahiye: " + note, ShopLifecycle.LINK, null,
                "Shop verification mein changes chahiye");
        return new MessageResponse("Changes request bhej diya");
    }

    @Transactional
    public MessageResponse reject(UUID adminId, UUID id, AdminDecisionRequest r) {
        ShopProfile p = lockAndCheck(id, r.version());
        String note = r.note().trim();
        transition(p, adminId, ShopStatus.REJECTED, note);
        profiles.saveAndFlush(p);
        audit.log(adminId, "SHOP_REJECTED", "SHOP", p.getId(), "status=PENDING", "status=REJECTED, note=" + note);
        notifications.notify(p.getUserId(), NotificationType.SHOP_REJECTED,
                "Aapki shop verification reject ho gayi: " + note, ShopLifecycle.LINK, null,
                "Shop verification reject ho gayi");
        return new MessageResponse("Shop reject ho gayi");
    }

    @Transactional
    public MessageResponse deletePhoto(UUID adminId, UUID id, UUID photoId, String reason) {
        ShopProfile p = profiles.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHOP_NOT_FOUND", "Shop nahi mili"));
        ShopPhoto photo = photos.findByIdAndShopId(photoId, id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "PHOTO_NOT_FOUND", "Photo nahi mili"));
        if (reason == null || reason.isBlank()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "Photo hatane ka reason zaroori hai");
        }
        if (photo.isBoard()) {
            throw new ApiException(HttpStatus.CONFLICT, "BOARD_PHOTO_PROTECTED",
                    "Board photo yahan se nahi hat sakti. Request changes bhejo, owner nayi board photo lagayega.");
        }
        if (photos.countByShopId(id) <= ShopReadiness.MIN_PHOTOS) {
            throw new ApiException(HttpStatus.CONFLICT, "MIN_PHOTOS",
                    "Isse " + ShopReadiness.MIN_PHOTOS + " se kam photos bachengi. Request changes bhejo.");
        }
        String why = reason.trim().length() > 200 ? reason.trim().substring(0, 200) : reason.trim();
        photoService.removePhoto(photo);
        rankScore.refresh(p);
        audit.log(adminId, "SHOP_PHOTO_REMOVED", "SHOP", p.getId(), "photo=" + photoId, "reason=" + why);
        notifications.notify(p.getUserId(), NotificationType.SHOP_PHOTO_REMOVED,
                "Admin ne aapki ek shop photo hata di: " + why + ". Behtar photo upload kar sakte ho.",
                ShopLifecycle.LINK, null, "Shop photo hata di gayi");
        return new MessageResponse("Photo hata di gayi");
    }

    // ---------- helpers ----------

    private ShopProfile lockAndCheck(UUID id, Long version) {
        ShopProfile p = profiles.findByIdForUpdate(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHOP_NOT_FOUND", "Shop nahi mili"));
        if (!p.getVersion().equals(version)) {
            throw new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT",
                    "Yeh shop kisi aur ne abhi badal di. Page dobara kholo.");
        }
        if (p.getStatus() != ShopStatus.PENDING) {
            throw new ApiException(HttpStatus.CONFLICT, "NOT_PENDING", "Sirf PENDING shop par yeh action ho sakta hai");
        }
        return p;
    }

    private void transition(ShopProfile p, UUID adminId, ShopStatus to, String note) {
        ShopStatus from = p.getStatus();
        p.setStatus(to);
        p.setReviewNote(note);
        p.setReviewedBy(adminId);
        p.setReviewedAt(Instant.now());
        history.save(ShopReviewHistory.of(p.getId(), adminId, from, to, note));
    }

    private List<String> flags(ShopProfile p) {
        List<String> flags = new ArrayList<>();
        if (p.getGstin() != null) {
            long n = profiles.countByGstinAndIdNot(p.getGstin(), p.getId());
            if (n > 0) flags.add("GSTIN " + p.getGstin() + " " + n + " aur shop par bhi hai");
        }
        for (ShopDocument d : documents.findByShopIdOrderByCreatedAtAsc(p.getId())) {
            if (d.getDocumentNumber() == null) continue;
            long n = documents.countByTypeAndDocumentNumberAndShopIdNot(d.getType(), d.getDocumentNumber(), p.getId());
            if (n > 0) {
                flags.add(d.getType() + " number " + d.getDocumentNumber() + " " + n + " aur shop par bhi hai");
            }
        }
        return flags;
    }

    private ShopProfile find(UUID id) {
        return profiles.findById(id)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "SHOP_NOT_FOUND", "Shop nahi mili"));
    }

    private AdminSummary summary(ShopProfile p, User user) {
        return new AdminSummary(p.getId(), p.getUserId(), user == null ? null : user.getFullName(),
                user == null ? null : user.getEmail(), p.getStatus(), p.getShopName(), p.getCategory(),
                p.getState(), p.getCity(), p.getRankScore(), p.getSubmittedAt(), p.getVersion());
    }
}