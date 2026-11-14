package com.cookiegram.service;

import java.util.Optional;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.cookiegram.model.Customer;
import com.cookiegram.repository.CustomerRepository;

@Service
public class CustomerService {

    private final CustomerRepository customerRepository;
    private final PasswordEncoder passwordEncoder;

    public CustomerService(
            CustomerRepository customerRepository,
            PasswordEncoder passwordEncoder) {

        this.customerRepository = customerRepository;
        this.passwordEncoder = passwordEncoder;
    }

    public Customer registerCustomer(
            String firstName,
            String lastName,
            String email,
            String password) {

        if (customerRepository.existsByEmailIgnoreCase(email)) {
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

    public Optional<Customer> findByEmail(String email) {
        return customerRepository.findByEmailIgnoreCase(email);
    }
}