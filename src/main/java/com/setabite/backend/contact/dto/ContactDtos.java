package com.setabite.backend.contact.dto;

import com.setabite.backend.contact.enums.ContactCategory;
import com.setabite.backend.contact.enums.ContactStatus;
import jakarta.validation.constraints.*;

import java.time.Instant;
import java.util.UUID;

public final class ContactDtos {

    private ContactDtos() {
    }

    /** "website" honeypot hai: form mein chhupa hua field, insaan ise khali chhodta hai. */
    public record ContactRequest(
            @NotBlank(message = "Naam daalo") @Size(max = 100) String name,
            @NotBlank(message = "Mobile number daalo")
            @Pattern(regexp = "^[6-9]\\d{9}$", message = "10 digit ka valid mobile number daalo") String phone,
            @Email(message = "Valid email daalo") @Size(max = 254) String email,
            @Size(max = 100) String city,
            @NotNull(message = "Category chuno") ContactCategory category,
            @NotBlank(message = "Message likho") @Size(max = 1000, message = "Message 1000 characters tak") String message,
            @Size(max = 200) String website) {
    }

    public record ContactPatchRequest(@NotNull Long version, ContactStatus status, @Size(max = 1000) String adminNote) {
    }

    public record ContactView(UUID id, UUID userId, String name, String phone, String email, String city,
                              ContactCategory category, String message, ContactStatus status, String adminNote,
                              UUID handledBy, Instant handledAt, Instant createdAt, Long version) {
    }
}