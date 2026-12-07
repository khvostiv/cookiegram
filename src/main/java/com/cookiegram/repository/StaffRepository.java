package com.cookiegram.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.cookiegram.model.Staff;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

@Repository
public interface StaffRepository extends JpaRepository<Staff, Long> {
	Optional<Staff> findByEmailIgnoreCase(String email);
	boolean existsByEmailIgnoreCase(String email);
	
	/**
	 * Locks a staff account during assignment and
	 * account activation operations.
	 *
	 * @param id staff identifier
	 * @return locked staff account
	 */
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT s FROM Staff s WHERE s.id = :id")
	Optional<Staff> findByIdForUpdate(@Param("id") Long id);
}

