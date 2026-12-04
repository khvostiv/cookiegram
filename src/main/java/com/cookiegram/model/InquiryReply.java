package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Persistent InquiryReply record. */
@Entity
@Table(name = "inquiry_replies")
@Getter
@Setter
@NoArgsConstructor
public class InquiryReply {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false)
	private Long inquiryId;
	@Column(nullable = false, length = 40)
	private String authorRole;
	@Column(nullable = false, length = 4000)
	private String message;
	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
	@Version
	private Long version;
}
