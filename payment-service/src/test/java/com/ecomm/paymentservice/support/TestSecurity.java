package com.ecomm.paymentservice.support;

import com.ecomm.paymentservice.security.CurrentUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public final class TestSecurity {

    private TestSecurity() {
    }

    public static void loginAs(UUID userId, String... roles) {
        CurrentUser principal = new CurrentUser(userId, "user@example.com");
        List<SimpleGrantedAuthority> authorities = Arrays.stream(roles)
                .map(SimpleGrantedAuthority::new)
                .toList();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, authorities));
    }

    public static void logout() {
        SecurityContextHolder.clearContext();
    }
}
