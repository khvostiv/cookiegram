package com.cookiegram.repository;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import com.cookiegram.model.CustomerPasswordResetToken;
import jakarta.persistence.LockModeType;

@Repository
public interface CustomerPasswordResetTokenRepository extends JpaRepository<CustomerPasswordResetToken, Long> {

	Optional<CustomerPasswordResetToken> findByTokenHash(String tokenHash);
	Optional<CustomerPasswordResetToken> findTopByCustomerIdOrderByCreatedAtDesc(Long customerId);
	List<CustomerPasswordResetToken> findByCustomerIdAndUsedFalse(Long customerId);

	@Query("SELECT t.customer.id FROM CustomerPasswordResetToken t WHERE t.tokenHash = :hash")
	Optional<Long> findCustomerIdByTokenHash(@Param("hash") String hash);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT t FROM CustomerPasswordResetToken t " + "WHERE t.tokenHash = :hash")
	Optional<CustomerPasswordResetToken> findByHashForUpdate(@Param("hash") String hash);
}
