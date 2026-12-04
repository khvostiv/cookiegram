package com.cookiegram.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.cookiegram.model.CustomerInquiry;

/** Database access for CustomerInquiry records. */
public interface CustomerInquiryRepository extends JpaRepository<CustomerInquiry, Long> {
	List<CustomerInquiry> findByCustomerIdOrderByIdDesc(Long customerId);

	boolean existsByAssignedStaffIdAndStatusNot(Long assignedStaffId, String status);

	java.util.List<CustomerInquiry> findByAssignedStaffIdOrderByIdDesc(Long assignedStaffId);

}
