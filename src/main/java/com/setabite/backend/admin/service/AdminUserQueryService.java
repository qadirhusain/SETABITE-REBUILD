package com.setabite.backend.admin.service;

import com.setabite.backend.admin.dto.AdminUserDtos.*;
import com.setabite.backend.common.dto.PageResponse;
import com.setabite.backend.common.exception.ApiException;
import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import com.setabite.backend.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/** Sirf padhne wala. Password hash aur Google sub kabhi bahar nahi jaate. */
@Service
@RequiredArgsConstructor
public class AdminUserQueryService {

    private final UserRepository users;
    private final EntityManager em;

    @Transactional(readOnly = true)
    public PageResponse<UserSummary> list(String q, Role role, AccountState state, int page, int size) {
        PageRequest pageable = PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, 100),
                Sort.by("createdAt").descending());
        Page<User> result = users.findAll(filter(q, role, state), pageable);
        return PageResponse.of(result, result.getContent().stream().map(this::summary).toList());
    }

    @Transactional(readOnly = true)
    public UserDetail detail(UUID id) {
        User u = users.findById(id).orElseThrow(() ->
                new ApiException(HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "User nahi mila"));
        InfluencerInfo influencer = u.getRole() == Role.INFLUENCER ? influencerInfo(id) : null;
        ShopInfo shop = u.getRole() == Role.SHOPKEEPER ? shopInfo(id) : null;
        return new UserDetail(summary(u), u.isEmailVerified(), u.getPasswordHash() != null,
                u.getGoogleSub() != null, u.getDisabledAt(), u.getDisabledBy(), u.getDisabledReason(),
                u.getDeletionRequestedAt(), u.getDeletedAt(),
                count("select count(p) from Payment p where p.userId = ?1", id), influencer, shop);
    }

    private Specification<User> filter(String q, Role role, AccountState state) {
        return (root, query, cb) -> {
            List<Predicate> and = new ArrayList<>();
            if (q != null && !q.isBlank()) {
                String text = q.strip();
                if (text.length() > 100) {
                    text = text.substring(0, 100);
                }
                // % aur _ ko normal character maano, warna "%" se sab match ho jaata
                String like = "%" + text.toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
                and.add(cb.or(cb.like(cb.lower(root.get("fullName")), like, '\\'),
                        cb.like(cb.lower(root.get("email")), like, '\\'),
                        cb.like(root.get("phone"), like, '\\')));
            }
            if (role != null) {
                and.add(cb.equal(root.get("role"), role));
            }
            if (state != null) {
                switch (state) {
                    case DELETED -> and.add(cb.isNotNull(root.get("deletedAt")));
                    case DISABLED -> {
                        and.add(cb.isNotNull(root.get("disabledAt")));
                        and.add(cb.isNull(root.get("deletedAt")));
                    }
                    case DELETION_REQUESTED -> {
                        and.add(cb.isNotNull(root.get("deletionRequestedAt")));
                        and.add(cb.isNull(root.get("deletedAt")));
                        and.add(cb.isNull(root.get("disabledAt")));
                    }
                    case UNVERIFIED -> {
                        and.add(cb.isFalse(root.get("emailVerified")));
                        and.add(cb.isNull(root.get("disabledAt")));
                        and.add(cb.isNull(root.get("deletionRequestedAt")));
                    }
                    case ACTIVE -> {
                        and.add(cb.isTrue(root.get("emailVerified")));
                        and.add(cb.isNull(root.get("disabledAt")));
                        and.add(cb.isNull(root.get("deletionRequestedAt")));
                    }
                }
            }
            return cb.and(and.toArray(Predicate[]::new));
        };
    }

    private UserSummary summary(User u) {
        AccountState state = u.getDeletedAt() != null ? AccountState.DELETED
                : u.isDisabled() ? AccountState.DISABLED
                : u.getDeletionRequestedAt() != null ? AccountState.DELETION_REQUESTED
                : !u.isEmailVerified() ? AccountState.UNVERIFIED
                : AccountState.ACTIVE;
        return new UserSummary(u.getId(), u.getFullName(), u.getEmail(), u.getPhone(), u.getRole(), u.getState(),
                u.getCity(), state, u.getCreatedAt());
    }

    private InfluencerInfo influencerInfo(UUID userId) {
        List<Object[]> rows = em.createQuery("select p.id, p.status, p.instagramUsername, p.feePerVideoPaise, "
                        + "p.followersCount from InfluencerProfile p where p.userId = ?1", Object[].class)
                .setParameter(1, userId).getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        Object[] r = rows.getFirst();
        UUID id = (UUID) r[0];
        long open = count("select count(h) from HireRequest h where h.influencerId = ?1 and h.status in "
                + "(com.setabite.backend.hiring.enums.HireStatus.REQUESTED, "
                + "com.setabite.backend.hiring.enums.HireStatus.AWAITING_PAYMENT, "
                + "com.setabite.backend.hiring.enums.HireStatus.ACCEPTED, "
                + "com.setabite.backend.hiring.enums.HireStatus.DISPUTED)", id);
        long payouts = count("select count(p) from Payout p where p.influencerId = ?1 and p.status <> "
                + "com.setabite.backend.payment.enums.PayoutStatus.PAID", id);
        return new InfluencerInfo(id, String.valueOf(r[1]), (String) r[2], (Long) r[3], (Long) r[4], open, payouts);
    }

    private ShopInfo shopInfo(UUID userId) {
        List<Object[]> rows = em.createQuery("select s.id, s.status, s.shopName from ShopProfile s "
                + "where s.userId = ?1", Object[].class).setParameter(1, userId).getResultList();
        if (rows.isEmpty()) {
            return null;
        }
        Object[] r = rows.getFirst();
        UUID id = (UUID) r[0];
        return new ShopInfo(id, String.valueOf(r[1]), (String) r[2],
                count("select count(o) from PlanOrder o where o.shopId = ?1", id),
                count("select count(o) from PlanOrder o where o.shopId = ?1 and o.status = "
                        + "com.setabite.backend.hiring.enums.OrderStatus.ACTIVE", id));
    }

    private long count(String jpql, Object param) {
        return em.createQuery(jpql, Long.class).setParameter(1, param).getSingleResult();
    }
}