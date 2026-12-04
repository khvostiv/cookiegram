package com.cookiegram.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.cookiegram.model.Faq;

/** Database access for Faq records. */
public interface FaqRepository extends JpaRepository<Faq, Long> {
	List<Faq> findByArchivedFalseOrderByDisplayOrderAscIdAsc();

	List<Faq> findByPublishedTrueAndArchivedFalseOrderByDisplayOrderAscIdAsc();
}
