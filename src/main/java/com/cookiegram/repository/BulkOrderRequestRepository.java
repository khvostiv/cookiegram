package com.cookiegram.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import com.cookiegram.model.BulkOrderRequest;

public interface BulkOrderRequestRepository
        extends JpaRepository<BulkOrderRequest, Long> {

    List<BulkOrderRequest> findByCustomerIdOrderByIdDesc(
            Long customerId);

    Optional<BulkOrderRequest>
        findByGuestTrackingTokenHashAndCustomerIdIsNull(
            String guestTrackingTokenHash);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM BulkOrderRequest r WHERE r.id = :id")
    Optional<BulkOrderRequest> findByIdForUpdate(
            @Param("id") Long id);
}