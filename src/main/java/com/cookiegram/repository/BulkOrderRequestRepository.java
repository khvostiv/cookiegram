package com.cookiegram.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.cookiegram.model.BulkOrderRequest;

/** Database access for BulkOrderRequest records.*/
public interface BulkOrderRequestRepository extends JpaRepository<BulkOrderRequest, Long> {
	List<BulkOrderRequest> findByCustomerIdOrderByIdDesc(Long customerId);

	@org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
	@org.springframework.data.jpa.repository.Query("SELECT r FROM BulkOrderRequest r WHERE r.id = :id")
	java.util.Optional<BulkOrderRequest> findByIdForUpdate(
			@org.springframework.data.repository.query.Param("id") Long id);

}
