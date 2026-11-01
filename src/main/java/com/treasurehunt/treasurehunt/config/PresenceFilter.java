package com.treasurehunt.treasurehunt.config;

import com.treasurehunt.treasurehunt.repository.AppUserRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.LocalDateTime;

@Component
public class PresenceFilter extends OncePerRequestFilter {

    private final AppUserRepository users;

    public PresenceFilter(AppUserRepository users) {
        this.users = users;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.isAuthenticated() && request.getRequestURI().startsWith("/api/")
                && !"anonymousUser".equals(auth.getName())) {
            try {
                users.touch(auth.getName(), LocalDateTime.now());
            } catch (Exception ignored) { /* presence is best-effort */ }
        }
        chain.doFilter(request, response);
    }
}