package com.setabite.backend.user.repository;

import com.setabite.backend.user.entity.User;
import com.setabite.backend.user.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSub(String googleSub);

    // user maujood hai aur disabled nahi: har request par (cache ke saath) yahi check hota hai
    boolean existsByIdAndDisabledAtIsNull(UUID id);

    // disabled users delete nahi hote: warna banned user wahi email dobara register kar leta
    @Modifying
    @Query("delete from User u where u.emailVerified = false and u.disabledAt is null "
            + "and u.updatedAt < :cutoff")
    int deleteUnverifiedUpdatedBefore(@Param("cutoff") Instant cutoff);

    List<User> findByRole(Role role);
}