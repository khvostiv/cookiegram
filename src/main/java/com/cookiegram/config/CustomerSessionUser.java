package com.cookiegram.config;

import com.cookiegram.model.Customer;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;

// Retains the login-time credential fingerprint after Spring erases credentials.
public final class CustomerSessionUser extends User {
    private static final long serialVersionUID = 1L;
    private final String securityStamp;

    public CustomerSessionUser(Customer customer) {
        super(customer.getEmail(), customer.getPassword(),
                AuthorityUtils.createAuthorityList("ROLE_CUSTOMER"));
        this.securityStamp = CustomerAccessFilter.securityStamp(customer);
    }

    public String getSecurityStamp() {
        return securityStamp;
    }
}
