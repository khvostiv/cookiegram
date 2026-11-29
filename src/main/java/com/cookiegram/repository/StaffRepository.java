package com.cookiegram.repository;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.cookiegram.model.Staff;

@Repository
public interface StaffRepository extends JpaRepository<Staff, Long> {
	Optional<Staff> findByEmailIgnoreCase(String email);
	boolean existsByEmailIgnoreCase(String email);
}
