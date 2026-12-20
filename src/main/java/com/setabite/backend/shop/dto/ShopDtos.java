package com.setabite.backend.shop.dto;

import com.setabite.backend.shop.enums.ShopDocumentType;
import com.setabite.backend.shop.enums.ShopPhotoSlot;
import com.setabite.backend.shop.enums.ShopStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class ShopDtos {

    private ShopDtos() {
    }

    public record UpdateShopRequest(
            @NotBlank(message = "Shop ka naam daalo") @Size(max = 120) String shopName,
            @NotBlank(message = "Owner ka naam daalo") @Size(max = 100) String ownerName,
            @NotBlank(message = "Category chuno") @Size(max = 60) String category,
            @NotBlank(message = "Poora address daalo")
            @Size(min = 10, max = 300, message = "Address 10 se 300 characters ka rakho") String address,
            @NotBlank(message = "State chuno") @Size(max = 100) String state,
            @NotBlank(message = "City chuno") @Size(max = 100) String city,
            @NotBlank(message = "Pincode daalo")
            @Pattern(regexp = "^[1-9][0-9]{5}$", message = "Pincode 6 digit ka hona chahiye") String pincode,
            @Size(max = 15) String gstin,
            @Size(max = 300) String googleMapsUrl) {
    }

    public record ReorderPhotosRequest(
            @NotNull(message = "Photos ki list do") @Size(min = 1, max = 8) List<UUID> photoIds) {
    }

    public record DocumentResponse(UUID id, ShopDocumentType type, String documentNumber, String contentType,
                                   long sizeBytes, Instant uploadedAt, String fileUrl) {
    }

    public record PhotoResponse(UUID id, ShopPhotoSlot slot, boolean board, int sortOrder,
                                String imageUrl, String thumbUrl) {
    }

    public record ShopProfileResponse(
            UUID id,
            ShopStatus status,
            String shopName,
            String ownerName,
            String category,
            String address,
            String state,
            String city,
            String pincode,
            String gstin,
            String googleMapsUrl,
            String reviewNote,
            Instant submittedAt,
            Instant reviewedAt,
            Long version,
            boolean editable,
            boolean canBuyPlan,
            List<DocumentResponse> documents,
            List<PhotoResponse> photos,
            List<String> missingForSubmit) {
    }

    // ---------- admin ----------

    public record AdminSummary(UUID id, UUID userId, String fullName, String email, ShopStatus status,
                               String shopName, String category, String state, String city, int rankScore,
                               Instant submittedAt, Long version) {
    }

    public record AdminHistoryEntry(UUID adminId, ShopStatus fromStatus, ShopStatus toStatus, String note,
                                    Instant createdAt) {
    }

    public record AdminDetail(AdminSummary summary, String phone, String ownerName, String address,
                              String pincode, String gstin, String googleMapsUrl, String reviewNote,
                              List<DocumentResponse> documents, List<PhotoResponse> photos,
                              List<AdminHistoryEntry> history, List<String> flags,
                              List<String> missingForSubmit) {
    }

    public record AdminApproveRequest(@NotNull Long version) {
    }

    public record AdminDecisionRequest(
            @NotNull Long version,
            @NotBlank(message = "Reason zaroori hai") @Size(max = 500) String note) {
    }
}