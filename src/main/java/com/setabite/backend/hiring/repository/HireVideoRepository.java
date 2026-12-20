package com.setabite.backend.hiring.repository;

import com.setabite.backend.hiring.entity.HireVideo;
import com.setabite.backend.hiring.enums.HireStatus;
import com.setabite.backend.hiring.enums.VideoStatus;
import com.setabite.backend.hiring.enums.WorkStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface HireVideoRepository extends JpaRepository<HireVideo, UUID> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from HireVideo v where v.id = :id")
    Optional<HireVideo> findByIdForUpdate(@Param("id") UUID id);

    List<HireVideo> findByHireRequestIdOrderByCreatedAtAsc(UUID hireRequestId);

    List<HireVideo> findByHireRequestIdInOrderByCreatedAtAsc(Collection<UUID> hireRequestIds);

    long countByHireRequestId(UUID hireRequestId);

    Page<HireVideo> findByStatus(VideoStatus status, Pageable pageable);

    long countByHireRequestIdAndStatusIn(UUID hireRequestId, Collection<VideoStatus> statuses);

    @Query("select v.id from HireVideo v where v.status = :status and v.approveBy < :now order by v.approveBy")
    List<UUID> findIdsReviewOverdue(@Param("status") VideoStatus status, @Param("now") Instant now, Pageable pageable);

    @Query("select v from HireVideo v where v.status = :status and v.approveBy > :now and v.approveBy <= :until")
    List<HireVideo> findReviewDueBetween(@Param("status") VideoStatus status, @Param("now") Instant now,
                                         @Param("until") Instant until, Pageable pageable);

    @Query("select count(v) from HireVideo v join HireRequest r on r.id = v.hireRequestId "
            + "where r.orderId = :orderId and r.status = :status and v.adsStatus <> :done")
    long countPendingAds(@Param("orderId") UUID orderId, @Param("status") HireStatus status,
                         @Param("done") WorkStatus done);
}