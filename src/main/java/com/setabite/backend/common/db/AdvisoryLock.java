package com.setabite.backend.common.db;

import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Postgres advisory lock: jab lock karne ke liye abhi koi row hi nahi hoti. Commit/rollback par apne aap chhutta hai. */
@Component
@RequiredArgsConstructor
public class AdvisoryLock {

    private final EntityManager entityManager;

    @Transactional(propagation = Propagation.MANDATORY)
    public void lock(String key) {
        entityManager.createNativeQuery(
                        "select count(*) from (select pg_advisory_xact_lock(hashtext(cast(:k as text)))) t")
                .setParameter("k", key)
                .getSingleResult();
    }
}