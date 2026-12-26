package com.setabite.backend.contact.service;

import com.setabite.backend.audit.service.AuditService;
import com.setabite.backend.common.db.AdvisoryLock;
import com.setabite.backend.common.dto.MessageResponse;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.contact.dto.ContactDtos.*;
import com.setabite.backend.contact.entity.ContactMessage;
import com.setabite.backend.contact.enums.ContactCategory;
import com.setabite.backend.contact.enums.ContactStatus;
import com.setabite.backend.contact.repository.ContactMessageRepository;
import com.setabite.backend.notification.enums.NotificationType;
import com.setabite.backend.notification.service.AdminNotifier;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ContactService {

    private static final int MAX_PER_PHONE_PER_DAY = 5;
    private static final Duration DUPLICATE_WINDOW = Duration.ofMinutes(10);
    private static final MessageResponse RECEIVED =
            new MessageResponse("Aapka message mil gaya. Hum jald sampark karenge.");

    private final ContactMessageRepository messages;
    private final AdvisoryLock advisoryLock;
    private final AdminNotifier adminNotifier;
    private final AuditService audit;

    @Transactional
    public MessageResponse submit(UUID userId, ContactRequest r) {
        if (r.website() != null && !r.website().isBlank()) {
            return RECEIVED;                       // bot: success dikhao, save mat karo
        }
        String name = singleLine(r.name());
        String message = plain(r.message());
        if (name.isEmpty() || message.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", "Naam aur message likho");
        }
        advisoryLock.lock("contact:" + r.phone()); // double click / parallel submit ek-ek karke
        Instant now = Instant.now();
        if (messages.existsByPhoneAndMessageAndCreatedAtAfter(r.phone(), message, now.minus(DUPLICATE_WINDOW))) {
            return RECEIVED;
        }
        if (messages.countByPhoneAndCreatedAtAfter(r.phone(), now.minus(Duration.ofDays(1))) >= MAX_PER_PHONE_PER_DAY) {
            throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "CONTACT_LIMIT",
                    "Aaj ke liye kaafi messages aa chuke hain. Hum jald sampark karenge.");
        }

        ContactMessage m = new ContactMessage();
        m.setUserId(userId);
        m.setName(name);
        m.setPhone(r.phone());
        m.setEmail(emptyToNull(r.email()));
        m.setCity(emptyToNull(r.city()));
        m.setCategory(r.category());
        m.setMessage(message);
        messages.saveAndFlush(m);
        adminNotifier.notifyAdmins(NotificationType.CONTACT_NEW, "Naya contact message: " + r.category(),
                "/admin/contacts/" + m.getId(), "CONTACT:" + m.getId(), null);
        return RECEIVED;
    }

    @Transactional(readOnly = true)
    public PageResponse<ContactView> list(ContactStatus status, ContactCategory category, int page, int size) {
        Sort sort = status == ContactStatus.NEW ? Sort.by("createdAt").ascending()
                : Sort.by("createdAt").descending();
        PageRequest p = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100), sort);
        Page<ContactMessage> result;
        if (status != null && category != null) {
            result = messages.findByStatusAndCategory(status, category, p);
        } else if (status != null) {
            result = messages.findByStatus(status, p);
        } else if (category != null) {
            result = messages.findByCategory(category, p);
        } else {
            result = messages.findAll(p);
        }
        return PageResponse.of(result, result.getContent().stream().map(this::view).toList());
    }

    @Transactional(readOnly = true)
    public ContactView get(UUID id) {
        return view(find(id));
    }

    @Transactional
    public ContactView patch(UUID adminId, UUID id, ContactPatchRequest r) {
        ContactMessage m = find(id);
        if (!m.getVersion().equals(r.version())) {
            throw new ApiException(HttpStatus.CONFLICT, "VERSION_CONFLICT",
                    "Yeh message kisi aur admin ne abhi badal diya. Page dobara kholo.");
        }
        if (r.status() == null && r.adminNote() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "NOTHING_TO_UPDATE", "Status ya note bhejo");
        }
        String before = "status=" + m.getStatus();
        if (r.status() != null && r.status() != m.getStatus()) {
            if (!m.getStatus().canMoveTo(r.status())) {
                throw new ApiException(HttpStatus.CONFLICT, "INVALID_STATE",
                        m.getStatus() + " se " + r.status() + " nahi kar sakte");
            }
            m.setStatus(r.status());
        }
        if (r.adminNote() != null) {
            m.setAdminNote(emptyToNull(r.adminNote()));
        }
        m.setHandledBy(adminId);
        m.setHandledAt(Instant.now());
        messages.saveAndFlush(m);
        audit.log(adminId, "CONTACT_UPDATED", "CONTACT", m.getId(), before, "status=" + m.getStatus());
        return view(m);
    }

    private ContactMessage find(UUID id) {
        return messages.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "CONTACT_NOT_FOUND", "Message nahi mila"));
    }

    private ContactView view(ContactMessage m) {
        return new ContactView(m.getId(), m.getUserId(), m.getName(), m.getPhone(), m.getEmail(), m.getCity(),
                m.getCategory(), m.getMessage(), m.getStatus(), m.getAdminNote(), m.getHandledBy(),
                m.getHandledAt(), m.getCreatedAt(), m.getVersion());
    }

    /** Newline aur tab rehne dete hain, baaki control characters hatate hain (NUL Postgres mein save nahi hota). */
    static String plain(String s) {
        return s.replace("\r\n", "\n").replaceAll("[\\p{Cc}&&[^\n\t]]", "").strip();
    }

    static String singleLine(String s) {
        return s.replaceAll("\\p{Cc}+", " ").strip();
    }

    private static String emptyToNull(String s) {
        if (s == null) {
            return null;
        }
        String t = singleLine(s);
        return t.isEmpty() ? null : t;
    }
}