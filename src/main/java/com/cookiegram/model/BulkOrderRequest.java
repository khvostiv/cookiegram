package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Persistent BulkOrderRequest record. */
@Entity
@Table(name = "bulk_order_requests")
@Getter
@Setter
@NoArgsConstructor
public class BulkOrderRequest {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false)
	private Long customerId;
	@Column(nullable = false)
	private Long productId;
	private int quantity;
	@Column(nullable = false, length = 150)
	private String occasion;
	@Column(nullable = false, length = 4000)
	private String requirements;
	@Column(nullable = false)
	private java.time.LocalDate requiredDate;
	@Column(nullable = false, length = 10)
	private String requiredTime;
	@Column(nullable = false, length = 30)
	private String orderMethod;
	@Column(nullable = false, length = 30)
	private String status = "Pending";
	@Column(length = 2000)
	private String ownerNotes;
	private Long linkedOrderId;
	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
	@Version
	private Long version;
}
