package com.carenest.backend.core.observability;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class RequestCorrelationFilterTest {

    private RequestCorrelationFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RequestCorrelationFilter();
        MDC.clear();
    }

    @Test
    @DisplayName("Should use valid inbound X-Request-Id and populate MDC and response header")
    void shouldUseValidInboundRequestId() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        String inboundId = "custom-req-id-12345";
        request.addHeader(RequestCorrelationFilter.CORRELATION_ID_HEADER, inboundId);

        AtomicReference<String> mdcValInChain = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcValInChain.set(MDC.get(RequestCorrelationFilter.MDC_KEY));
            return null;
        }).when(filterChain).doFilter(request, response);

        filter.doFilter(request, response, filterChain);

        assertThat(mdcValInChain.get()).isEqualTo(inboundId);
        assertThat(response.getHeader(RequestCorrelationFilter.CORRELATION_ID_HEADER)).isEqualTo(inboundId);
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("Should generate UUID when inbound X-Request-Id is missing")
    void shouldGenerateUuidWhenHeaderMissing() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        AtomicReference<String> mdcValInChain = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcValInChain.set(MDC.get(RequestCorrelationFilter.MDC_KEY));
            return null;
        }).when(filterChain).doFilter(request, response);

        filter.doFilter(request, response, filterChain);

        String generatedId = response.getHeader(RequestCorrelationFilter.CORRELATION_ID_HEADER);
        assertThat(generatedId).isNotNull();
        assertThat(UUID.fromString(generatedId)).isNotNull();
        assertThat(mdcValInChain.get()).isEqualTo(generatedId);
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("Should generate new UUID when inbound X-Request-Id contains unsafe or CRLF characters")
    void shouldGenerateUuidForUnsafeHeader() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        request.addHeader(RequestCorrelationFilter.CORRELATION_ID_HEADER, "invalid\r\nHeaderInjection: true");

        AtomicReference<String> mdcValInChain = new AtomicReference<>();
        doAnswer(invocation -> {
            mdcValInChain.set(MDC.get(RequestCorrelationFilter.MDC_KEY));
            return null;
        }).when(filterChain).doFilter(request, response);

        filter.doFilter(request, response, filterChain);

        String generatedId = response.getHeader(RequestCorrelationFilter.CORRELATION_ID_HEADER);
        assertThat(generatedId).isNotNull().isNotEqualTo("invalid\r\nHeaderInjection: true");
        assertThat(UUID.fromString(generatedId)).isNotNull();
        assertThat(mdcValInChain.get()).isEqualTo(generatedId);
        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }

    @Test
    @DisplayName("Should clear MDC even if filter chain throws an exception")
    void shouldClearMdcOnException() throws ServletException, IOException {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        FilterChain filterChain = mock(FilterChain.class);

        doThrow(new RuntimeException("Simulated Filter Failure")).when(filterChain).doFilter(request, response);

        try {
            filter.doFilter(request, response, filterChain);
        } catch (RuntimeException ignored) {
        }

        assertThat(MDC.get(RequestCorrelationFilter.MDC_KEY)).isNull();
    }
}
