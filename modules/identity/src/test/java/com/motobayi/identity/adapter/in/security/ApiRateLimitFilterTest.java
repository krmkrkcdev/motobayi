package com.motobayi.identity.adapter.in.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class ApiRateLimitFilterTest {

    private final ApiRateLimitFilter filter = new ApiRateLimitFilter(3, Duration.ofMinutes(1));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void eachUserHasOwnLimitAndExcessGets429WithRetryAfter() throws Exception {
        as("hakan");
        for (int i = 0; i < 3; i++) assertThat(call("/api/v1/me").getStatus()).isEqualTo(200);
        MockHttpServletResponse limited = call("/api/v1/me");
        assertThat(limited.getStatus()).isEqualTo(429);
        assertThat(limited.getHeader("Retry-After")).isEqualTo("60");
        assertThat(limited.getContentType()).startsWith("application/problem+json");
        assertThat(limited.getContentAsString()).contains("\"code\":\"rate-limit.exceeded\"");

        // Başka kullanıcı etkilenmez.
        as("ayse");
        assertThat(call("/api/v1/me").getStatus()).isEqualTo(200);
        assertThat(filter.trackedUsers()).isEqualTo(2);
    }

    @Test
    void nonApiAndAnonymousRequestsAreNotCounted() throws Exception {
        for (int i = 0; i < 10; i++) assertThat(call("/api/v1/me").getStatus()).isEqualTo(200);
        as("hakan");
        for (int i = 0; i < 10; i++) assertThat(call("/actuator/health").getStatus()).isEqualTo(200);
        assertThat(filter.trackedUsers()).isZero();
    }

    private static void as(String user) {
        var auth = new TestingAuthenticationToken(user, null, "ROLE_USER");
        auth.setAuthenticated(true);
        SecurityContextHolder.getContext().setAuthentication(auth);
    }

    private MockHttpServletResponse call(String uri) throws Exception {
        var request = new MockHttpServletRequest("GET", uri);
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
