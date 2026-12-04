package com.cookiegram.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Entity
@Table(name = "staff")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Staff {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String firstName;

    @Column(nullable = false)
    private String lastName;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(nullable = false)
    private String role;

    @Column(nullable = false)
    private boolean active = true;

    private String phone;
    private java.time.LocalDate employmentStartDate;
    @Column(length = 2000)
    private String notes;
    
    public Staff(Long id, String firstName, String lastName, String email,
                 String password, String role, boolean active) {
        this.id = id; this.firstName = firstName; this.lastName = lastName;
        this.email = email; this.password = password; this.role = role;
        this.active = active;
    }

}
