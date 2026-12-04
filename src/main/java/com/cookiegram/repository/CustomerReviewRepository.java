package com.cookiegram.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.cookiegram.model.CustomerReview;

/** Database access for CustomerReview records. */
public interface CustomerReviewRepository extends JpaRepository<CustomerReview, Long> {
	boolean existsByOrderId(Long orderId);

	List<CustomerReview> findByHiddenFalseOrderByIdDesc();

	List<CustomerReview> findByCustomerIdOrderByIdDesc(Long customerId);
}
