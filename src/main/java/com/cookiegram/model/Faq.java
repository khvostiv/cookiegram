package com.cookiegram.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import lombok.NoArgsConstructor;
import java.time.Instant;

/** Persistent Faq record. */
@Entity
@Table(name = "faqs")
@Getter
@Setter
@NoArgsConstructor
public class Faq {
	@Id
	@GeneratedValue(strategy = GenerationType.IDENTITY)
	private Long id;
	@Column(nullable = false, length = 300)
	private String question;
	@Column(nullable = false, length = 4000)
	private String answer;
	@Column(nullable = false, length = 100)
	private String category;
	private int displayOrder;
	private boolean published;
	private boolean archived;
	@Column(nullable = false, updatable = false)
	private Instant createdAt = Instant.now();
	@Version
	private Long version;
}
