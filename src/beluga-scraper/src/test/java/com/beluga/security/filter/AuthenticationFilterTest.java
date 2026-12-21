package com.beluga.security.filter;

import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.http.HttpHeaders.AUTHORIZATION;
import static org.springframework.http.HttpHeaders.WWW_AUTHENTICATE;

@ExtendWith(MockitoExtension.class)
class AuthenticationFilterTest {

    private static final String KEY = "secret-key";

    @Mock
    private FilterChain filterChain;

    private final AuthenticationFilter authenticationFilter = new AuthenticationFilter(KEY);

    @Test
    void shouldPassRequestOnWithValidKey() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/jobs");
        request.addHeader(AUTHORIZATION, "Bearer " + KEY);
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldPassRequestOnWithLowercaseBearerScheme() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/jobs");
        request.addHeader(AUTHORIZATION, "bearer " + KEY);
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldReturnUnauthorizedWithoutAuthorizationHeader() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/jobs");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "Bearer wrong-key",
            "Bearer secret-key-with-suffix",
            "Bearer secret",
            "Bearer ",
            "Basic secret-key",
            "secret-key"
    })
    void shouldReturnUnauthorizedForInvalidAuthorizationHeader(final String authorizationHeader) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/jobs");
        request.addHeader(AUTHORIZATION, authorizationHeader);
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(any(), any());
    }

    @Test
    void shouldSendBearerChallengeAndEmptyBodyWhenUnauthorized() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/jobs");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        assertEquals("Bearer", response.getHeader(WWW_AUTHENTICATE));
        assertEquals("", response.getContentAsString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/actuator/health",
            "/actuator/health/liveness",
            "/actuator/health/readiness"
    })
    void shouldNotRequireKeyForHealthEndpoints(final String path) throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldNotRequireKeyForHealthEndpointUnderContextPath() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/beluga/actuator/health");
        request.setContextPath("/beluga");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        verify(filterChain).doFilter(request, response);
    }

    @Test
    void shouldRequireKeyForPathThatOnlyStartsWithHealthPath() throws Exception {
        final MockHttpServletRequest request = new MockHttpServletRequest("GET", "/actuator/healthz");
        final MockHttpServletResponse response = new MockHttpServletResponse();

        authenticationFilter.doFilter(request, response, filterChain);

        assertEquals(401, response.getStatus());
        verify(filterChain, never()).doFilter(any(), any());
    }
}