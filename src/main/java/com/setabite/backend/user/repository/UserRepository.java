package com.setabite.backend.user.repository;

import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID>, JpaSpecificationExecutor<User> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> findByIdForUpdate(@Param("id") UUID id);

    @Query("select u.id from User u where u.deletionRequestedAt is not null and u.deletedAt is null "
            + "and u.disabledAt is null and u.deletionRequestedAt <= :cutoff order by u.deletionRequestedAt")
    List<UUID> findIdsDueForDeletion(@Param("cutoff") Instant cutoff, Pageable pageable);

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSub(String googleSub);

    // user maujood hai aur disabled nahi: har request par (cache ke saath) yahi check hota hai
    boolean existsByIdAndDisabledAtIsNull(UUID id);

    // disabled users delete nahi hote: warna banned user wahi email dobara register kar leta
    @Modifying
    @Query("delete from User u where u.emailVerified = false and u.disabledAt is null "
            + "and u.deletionRequestedAt is null and u.updatedAt < :cutoff")
    int deleteUnverifiedUpdatedBefore(@Param("cutoff") Instant cutoff);

    List<User> findByRole(Role role);
}