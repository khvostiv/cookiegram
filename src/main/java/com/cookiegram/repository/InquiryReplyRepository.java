package com.cookiegram.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import com.cookiegram.model.InquiryReply;

/** Database access for InquiryReply records.*/
public interface InquiryReplyRepository extends JpaRepository<InquiryReply, Long> {
	List<InquiryReply> findByInquiryIdOrderByIdAsc(Long inquiryId);
}
