package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Persistent CustomerInquiry record. */
@Entity
@Table(name = "customer_inquiries")
@Getter
@Setter
@NoArgsConstructor
public class CustomerInquiry {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false)
	private Long customerId;
	@Column(nullable = false, length = 100)
	private String category;
	@Column(nullable = false, length = 200)
	private String subject;
	@Column(nullable = false, length = 4000)
	private String message;
	@Column(nullable = false, length = 30)
	private String status = "New";
	@Column(nullable = false, length = 20)
	private String priority = "Normal";
	private Long assignedStaffId;
	private java.time.LocalDate responseDeadline;
	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
	@Version
	private Long version;
}
