package com.ticketing.customer;

import java.util.Collection;
import java.util.List;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/**
 * The signed-in customer. Other modules receive it with {@code @AuthenticationPrincipal} and read
 * the customer's id, name and email from it, without another lookup.
 */
public final class CustomerPrincipal implements UserDetails {

    private static final List<GrantedAuthority> AUTHORITIES = List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER"));

    private final long id;
    private final String name;
    private final String email;
    private final String passwordHash;

    public CustomerPrincipal(long id, String name, String email, String passwordHash) {
        this.id = id;
        this.name = name;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public long id() { return id; }
    public String name() { return name; }
    public String email() { return email; }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() { return AUTHORITIES; }

    @Override
    public String getPassword() { return passwordHash; }

    @Override
    public String getUsername() { return email; }
}
