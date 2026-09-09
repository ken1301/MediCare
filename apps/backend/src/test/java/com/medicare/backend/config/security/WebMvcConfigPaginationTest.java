package com.medicare.backend.config.security;

import com.medicare.backend.features.family.interceptor.FamilyContextInterceptor;
import org.junit.jupiter.api.Test;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class WebMvcConfigPaginationTest {

    @Test
    void customizerCapsConfiguredPageSizeAtOperationalMaximum() {
        WebMvcConfig config = new WebMvcConfig(mock(FamilyContextInterceptor.class));
        org.springframework.test.util.ReflectionTestUtils.setField(config, "configuredMaxPageSize", 100);
        TestableResolver resolver = new TestableResolver();
        config.pageableCustomizer().customize(resolver);

        assertEquals(100, resolver.maxPageSize());
    }

    @Test
    void customizerCapsUnexpectedlyLargeConfigurationAtAbsoluteMaximum() {
        WebMvcConfig config = new WebMvcConfig(mock(FamilyContextInterceptor.class));
        org.springframework.test.util.ReflectionTestUtils.setField(config, "configuredMaxPageSize", 10_000);
        TestableResolver resolver = new TestableResolver();
        config.pageableCustomizer().customize(resolver);

        assertEquals(200, resolver.maxPageSize());
    }

    @Test
    void customizerKeepsPageSizePositiveWhenConfigurationIsInvalid() {
        WebMvcConfig config = new WebMvcConfig(mock(FamilyContextInterceptor.class));
        org.springframework.test.util.ReflectionTestUtils.setField(config, "configuredMaxPageSize", 0);
        TestableResolver resolver = new TestableResolver();
        config.pageableCustomizer().customize(resolver);

        assertEquals(1, resolver.maxPageSize());
    }

    private static final class TestableResolver extends PageableHandlerMethodArgumentResolver {
        private int maxPageSize() {
            return getMaxPageSize();
        }
    }
}
