package com.ticketing.shared.config;

import java.util.List;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.validation.annotation.Validated;

/**
 * HTTP Basic, stateless (no sessions, so no CSRF token is needed):
 * <ul>
 *   <li>{@code /api/admin/**}: the single configured admin;</li>
 *   <li>booking, {@code /api/bookings/**} and {@code /api/me/**}: a signed-in customer (the customer module supplies that
 *       authentication provider);</li>
 *   <li>everything else is public.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(SecurityConfig.AdminProperties.class)
class SecurityConfig {

    @Validated
    @ConfigurationProperties("app.admin")
    record AdminProperties(@NotBlank String username, @NotBlank String password) {
    }

    @Bean
    SecurityFilterChain apiSecurity(HttpSecurity http, List<AuthenticationProvider> providers) throws Exception {
        http.authenticationManager(new ProviderManager(providers))
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/me/**", "/api/bookings/**").hasRole("CUSTOMER")
                        .requestMatchers(HttpMethod.POST, "/api/events/*/bookings").hasRole("CUSTOMER")
                        .anyRequest().permitAll())
                .httpBasic(Customizer.withDefaults())
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS));
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /** Tried after the customer provider (order 1): admin requests are rare. */
    @Bean
    @Order(2)
    AuthenticationProvider adminAuthentication(AdminProperties admin, PasswordEncoder encoder) {
        DaoAuthenticationProvider provider = new DaoAuthenticationProvider(new InMemoryUserDetailsManager(
                User.withUsername(admin.username())
                        .password(encoder.encode(admin.password()))
                        .roles("ADMIN")
                        .build()));
        provider.setPasswordEncoder(encoder);
        return provider;
    }
}
