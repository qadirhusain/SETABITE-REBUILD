package com.setabite.backend.admin.service;

import com.setabite.backend.admin.dto.AdminUserDtos.DashboardView;
import com.setabite.backend.contact.enums.ContactStatus;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.OrderStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import com.setabite.backend.payment.enums.PayoutStatus;
import com.setabite.backend.payment.enums.RefundStatus;
import com.setabite.backend.shop.enums.ShopStatus;
import com.setabite.backend.user.enums.Role;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

@Service
@RequiredArgsConstructor
public class AdminDashboardService {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");

    private final EntityManager em;

    @Transactional(readOnly = true)
    public DashboardView get() {
        Instant now = Instant.now();
        Instant monthStart = LocalDate.now(IST).withDayOfMonth(1).atStartOfDay(IST).toInstant();
        // net = captured - refunded. Purani month ka refund usi month se ghatta hai jisme payment aaya tha
        String net = "select coalesce(sum(p.amountPaise - p.refundedPaise), 0) from Payment p "
                + "where p.capturedAt is not null and p.capturedAt >= ?1";

        return new DashboardView(
                number("select count(u) from User u where u.role = ?1 and u.deletedAt is null "
                        + "and u.emailVerified = true", Role.SHOPKEEPER),
                number("select count(u) from User u where u.role = ?1 and u.deletedAt is null "
                        + "and u.emailVerified = true", Role.INFLUENCER),
                number("select count(u) from User u where u.disabledAt is not null and u.deletedAt is null"),
                number("select count(u) from User u where u.createdAt >= ?1 and u.emailVerified = true "
                        + "and u.deletedAt is null", now.minus(Duration.ofDays(7))),
                number("select count(p) from InfluencerProfile p where p.status = ?1", InfluencerStatus.PENDING),
                number("select count(s) from ShopProfile s where s.status = ?1", ShopStatus.PENDING),
                number("select count(o) from PlanOrder o where o.status = ?1", OrderStatus.ACTIVE),
                number("select count(r) from HireRequest r where r.status = ?1 and r.otherCity = true "
                        + "and r.travelPaise is null", HireStatus.AWAITING_PAYMENT),
                number("select count(r) from HireRequest r where r.status = ?1", HireStatus.DISPUTED),
                number("select count(v) from HireVideo v where v.status = ?1", VideoStatus.ISSUE),
                number("select count(p) from Payout p where p.status = ?1", PayoutStatus.PENDING),
                number("select coalesce(sum(p.amountPaise), 0) from Payout p where p.status = ?1",
                        PayoutStatus.PENDING),
                number("select count(p) from Payout p where p.status = ?1", PayoutStatus.ON_HOLD),
                number("select count(r) from Refund r where r.status = ?1", RefundStatus.FAILED),
                number("select count(p) from Payment p where p.disputedAt is not null"),
                number("select count(c) from ContactMessage c where c.status = ?1", ContactStatus.NEW),
                number("select count(u) from User u where u.deletionRequestedAt is not null and u.deletedAt is null"),
                number(net, Instant.EPOCH),
                number(net, monthStart));
    }

    private long number(String jpql, Object... params) {
        TypedQuery<Long> query = em.createQuery(jpql, Long.class);
        for (int i = 0; i < params.length; i++) {
            query.setParameter(i + 1, params[i]);
        }
        return query.getSingleResult();
    }
}