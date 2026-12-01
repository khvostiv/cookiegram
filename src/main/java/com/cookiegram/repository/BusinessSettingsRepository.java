package com.cookiegram.repository;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.cookiegram.model.BusinessSettings;

@Repository
public interface BusinessSettingsRepository extends JpaRepository<BusinessSettings, Long> {

}
