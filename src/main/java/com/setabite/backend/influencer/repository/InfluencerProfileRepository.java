package com.setabite.backend.influencer.repository;

import com.setabite.backend.influencer.entity.InfluencerProfile;
import com.setabite.backend.influencer.enums.InfluencerStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface InfluencerProfileRepository extends JpaRepository<InfluencerProfile, UUID> {

    Optional<InfluencerProfile> findByUserId(UUID userId);

    // row lock: do tab ek saath reel add / submit karein toh limit aur status check sahi rahe
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from InfluencerProfile p where p.userId = :userId")
    Optional<InfluencerProfile> findByUserIdForUpdate(@Param("userId") UUID userId);

    // do tab se pehli baar profile khulne par bhi sirf ek row banti hai
    @Modifying
    @Query(value = "insert into influencer_profiles (id, user_id, state, city) "
            + "values (:id, :userId, cast(:state as varchar), cast(:city as varchar)) "
            + "on conflict (user_id) do nothing", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id, @Param("userId") UUID userId,
                       @Param("state") String state, @Param("city") String city);

    boolean existsByInstagramUsernameAndStatusAndIdNot(String instagramUsername, InfluencerStatus status, UUID id);

    Page<InfluencerProfile> findByStatus(InfluencerStatus status, Pageable pageable);

    // khali string = filter nahi. Disabled users listing se hide
    @Query("select p from InfluencerProfile p join User u on u.id = p.userId "
            + "where p.status = :status and u.disabledAt is null and u.deletionRequestedAt is null "
            + "and (:state = '' or p.state = :state) "
            + "and (:city = '' or p.city = :city) "
            + "and (:niche = '' or lower(p.niche) = :niche)")
    Page<InfluencerProfile> searchPublic(@Param("status") InfluencerStatus status,
                                         @Param("state") String state, @Param("city") String city,
                                         @Param("niche") String niche, Pageable pageable);

    @Query("select p from InfluencerProfile p join User u on u.id = p.userId "
            + "where p.id = :id and p.status = :status and u.disabledAt is null and u.deletionRequestedAt is null")
    Optional<InfluencerProfile> findPublicById(@Param("id") UUID id, @Param("status") InfluencerStatus status);

    // bulk update: @Version aage nahi badhta, isliye admin ka version check hourly job se na toote
    @Modifying
    @Query("update InfluencerProfile p set p.rankScore = :score where p.id = :id and p.rankScore <> :score")
    int updateRankScore(@Param("id") UUID id, @Param("score") int score);

    // maxFee 0 = fee ki koi limit nahi
    @Query("select p from InfluencerProfile p join User u on u.id = p.userId "
            + "where p.status = :status and u.disabledAt is null and u.deletionRequestedAt is null and p.state = :state and p.city = :city "
            + "and (:maxFee = 0L or p.feePerVideoPaise <= :maxFee) "
            + "and (:niche = '' or lower(p.niche) = :niche)")
    Page<InfluencerProfile> searchSameCity(@Param("status") InfluencerStatus status, @Param("state") String state,
                                           @Param("city") String city, @Param("maxFee") long maxFee,
                                           @Param("niche") String niche, Pageable pageable);

    @Query("select p from InfluencerProfile p join User u on u.id = p.userId "
            + "where p.status = :status and u.disabledAt is null and u.deletionRequestedAt is null and u.deletionRequestedAt is null and (p.state <> :state or p.city <> :city) "
            + "and (:niche = '' or lower(p.niche) = :niche)")
    Page<InfluencerProfile> searchOtherCity(@Param("status") InfluencerStatus status, @Param("state") String state,
                                            @Param("city") String city, @Param("niche") String niche,
                                            Pageable pageable);
}