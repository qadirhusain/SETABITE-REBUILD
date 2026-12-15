package com.setabite.backend.auth.repository;

import com.setabite.backend.auth.entity.EmailOtp;
import com.setabite.backend.auth.enums.OtpPurpose;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface EmailOtpRepository extends JpaRepository<EmailOtp, UUID> {

    Optional<EmailOtp> findByUserIdAndPurpose(UUID userId, OtpPurpose purpose);

    // verify ke time row lock: parallel requests se 5-attempt limit bypass nahi hogi
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from EmailOtp o where o.userId = :userId and o.purpose = :purpose")
    Optional<EmailOtp> findForUpdateByUserIdAndPurpose(@Param("userId") UUID userId,
                                                       @Param("purpose") OtpPurpose purpose);
}