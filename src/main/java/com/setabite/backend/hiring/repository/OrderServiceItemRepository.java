package com.setabite.backend.hiring.repository;

import com.setabite.backend.hiring.entity.OrderServiceItem;
import com.setabite.backend.hiring.enums.WorkStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderServiceItemRepository extends JpaRepository<OrderServiceItem, UUID> {

    List<OrderServiceItem> findByOrderId(UUID orderId);

    Optional<OrderServiceItem> findByIdAndOrderId(UUID id, UUID orderId);

    long countByOrderIdAndStatusNot(UUID orderId, WorkStatus status);
}