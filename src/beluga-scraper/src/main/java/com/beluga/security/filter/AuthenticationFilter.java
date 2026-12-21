package com.beluga.security.filter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.WWW_AUTHENTICATE;

public class AuthenticationFilter extends OncePerRequestFilter {

    private static final String HEALTH_PATH = "/actuator/health";
    private static final String BEARER_PREFIX = "Bearer ";

    private final byte[] key;

    public AuthenticationFilter(final String key) {
        super();
        this.key = key.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected void doFilterInternal(final HttpServletRequest request,
                                    final HttpServletResponse response,
                                    final FilterChain filterChain) throws ServletException, IOException {
        if (!hasValidKey(request.getHeader(AUTHORIZATION))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader(WWW_AUTHENTICATE, "Bearer");
            return;
        }

        filterChain.doFilter(request, response);
    }

    private boolean hasValidKey(final String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.regionMatches(true, 0, BEARER_PREFIX, 0, BEARER_PREFIX.length())) {
            return false;
        }

        final String receivedKey = authorizationHeader.substring(BEARER_PREFIX.length());
        return MessageDigest.isEqual(key, receivedKey.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected boolean shouldNotFilter(final HttpServletRequest request) {
        final String path = request.getRequestURI().substring(request.getContextPath().length());
        return path.equals(HEALTH_PATH) || path.startsWith(HEALTH_PATH + "/");
    }
}
