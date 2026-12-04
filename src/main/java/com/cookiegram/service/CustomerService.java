package com.cookiegram.service;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;

/**
 * Provides business logic for CookieGram customer accounts.
 *
 * Handles customer registration, duplicate-email validation,
 * password encoding, and customer account lookup.
 */
@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;
    private final com.cookiegram.repository.StaffRepository staffRepository;

    /**
     * Creates the customer service with its required dependencies.
     *
     * @param customerRepository repository used to access customer accounts
     * @param passwordEncoder encoder used to securely store customer passwords
     */
    public CustomerService(
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder, com.cookiegram.repository.StaffRepository staffRepository) {

        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
        this.staffRepository = staffRepository;
    }

    /**
     * Registers a new customer account.
     *
     * Validates that the email is not already registered,
     * normalizes the email address, securely encodes the password,
     * and saves the customer to the database.
     *
     * @param firstName customer's first name
     * @param lastName customer's last name
     * @param email customer's email address
     * @param password customer's plain-text password before encoding
     * @return saved customer account
     * @throws IllegalArgumentException if the email is already registered
     */
    public Customer registerCustomer(
            String firstName,
            String lastName,
            String email,
            String password) {

        if (email == null || email.isBlank() || customerRepository.existsByEmailIgnoreCase(email.trim()) || staffRepository.existsByEmailIgnoreCase(email.trim())) {
            throw new IllegalArgumentException(
                "An account with this email already exists."
            );
        }

        Customer customer = new Customer();

        customer.setFirstName(firstName);
        customer.setLastName(lastName);
        customer.setEmail(email.trim().toLowerCase());
        customer.setPassword(
            passwordEncoder.encode(password)
        );

        return customerRepository.save(customer);
    }

    /**
     * Finds a customer account by email address.
     *
     * @param email customer email address
     * @return matching customer, or empty if no account exists
     */
    public Optional<Customer> findByEmail(String email) {
        return customerRepository.findByEmailIgnoreCase(email);
    }
}