package com.example.avibiotech.config;

import com.example.avibiotech.controller.AuthController;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

// Requires a valid Bearer token on every /api/v1/* request except the public allowlist below.
@Component
public class BearerTokenFilter extends OncePerRequestFilter {

    // Paths that require no authentication.
    private static final Set<String> PUBLIC_PREFIXES = Set.of(
        "/api/v1/auth/",                    // login endpoint itself
        "/api/v1/surveillance/proxy",       // <img> tag can't send Authorization header
        "/api/v1/surveillance/images/",     // same reason — snapshot gallery <img> tags
        "/index.html",
        "/favicon.ico"
    );

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain)
            throws ServletException, IOException {

        String path = request.getRequestURI();

        // Allow static assets (CSS/JS loaded from classpath:/static/)
        if (!path.startsWith("/api/")) {
            chain.doFilter(request, response);
            return;
        }

        // Allow public API paths
        for (String pub : PUBLIC_PREFIXES) {
            if (path.startsWith(pub)) {
                chain.doFilter(request, response);
                return;
            }
        }

        // Validate Bearer token
        String header = request.getHeader("Authorization");
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7).trim();
            if (AuthController.isValid(token)) {
                chain.doFilter(request, response);
                return;
            }
        }

        // Reject with 401
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        response.setContentType("application/json");
        response.getWriter().write("{\"error\":\"Unauthorized — please log in\"}");
    }
}
