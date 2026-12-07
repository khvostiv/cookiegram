package com.cookiegram.model;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Represents a CookieGram staff account.
 *
 * Supports role-based access, individual permissions,
 * employment information and account activation.
 *
 */
@Entity
@Table(name = "staff")
@Data
@NoArgsConstructor
@AllArgsConstructor
public class Staff {

    public static final Set<String> SUPPORTED_PERMISSIONS =
            Set.of(
                "MANAGE_ORDERS",
                "MANAGE_PREPARATION",
                "MANAGE_DELIVERY",
                "RESPOND_INQUIRIES",
                "MANAGE_BUSINESS_SETTINGS"
            );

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

    private LocalDate employmentStartDate;

    @Column(length = 2000)
    private String notes;

    /**
     * Stores explicitly assigned permission codes.
     *
     * A null value uses the existing role defaults.
     * An empty value represents no assigned permissions.
     */
    @Column(length = 255)
    private String permissionCodes;

    /**
     * Constructs a staff account using the original parameters.
     *
     * @param id staff identifier
     * @param firstName staff first name
     * @param lastName staff last name
     * @param email login email
     * @param password encoded password
     * @param role assigned role
     * @param active account activation status
     */
    public Staff(
            Long id,
            String firstName,
            String lastName,
            String email,
            String password,
            String role,
            boolean active) {

        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.password = password;
        this.role = role;
        this.active = active;
    }

    /**
     * Retrieves the effective permissions of this staff account.
     *
     * @return effective permission codes
     */
    @Transient
    public Set<String> getEffectivePermissions() {

        if ("OWNER".equalsIgnoreCase(role)) {
            return SUPPORTED_PERMISSIONS;
        }

        if (permissionCodes != null) {

            if (permissionCodes.isBlank()) {
                return Set.of();
            }

            return Arrays.stream(permissionCodes.split(","))
                    .map(String::trim)
                    .filter(SUPPORTED_PERMISSIONS::contains)
                    .collect(Collectors.toUnmodifiableSet());
        }

        if (role == null) {
            return Set.of();
        }

        return switch (
                role.toUpperCase(java.util.Locale.ROOT)) {

            case "BAKER" -> Set.of(
                    "MANAGE_PREPARATION",
                    "RESPOND_INQUIRIES");

            case "ORDER_TAKING" -> Set.of(
                    "MANAGE_ORDERS",
                    "RESPOND_INQUIRIES");

            case "DELIVERY" -> Set.of(
                    "MANAGE_DELIVERY",
                    "RESPOND_INQUIRIES");

            case "ADMIN" -> Set.of(
                    "RESPOND_INQUIRIES");

            default -> Set.of();
        };
    }

    /**
     * Determines whether the staff account has a permission.
     *
     * @param permission requested permission
     * @return true when assigned to an active account
     */
    public boolean hasPermission(String permission) {

        return active
                && getEffectivePermissions().contains(permission);
    }
}