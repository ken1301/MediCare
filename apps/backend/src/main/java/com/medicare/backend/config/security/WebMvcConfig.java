package com.medicare.backend.config.security;

import com.medicare.backend.features.family.interceptor.FamilyContextInterceptor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.data.web.PageableHandlerMethodArgumentResolver;
import org.springframework.data.web.config.PageableHandlerMethodArgumentResolverCustomizer;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.nio.file.Path;

/**
 * Registers Spring MVC interceptors.
 *
 * FamilyContextInterceptor is applied to all /families/** routes that need
 * the X-Family-Id header validated. Routes that don't send that header (e.g.
 * GET /families/my-list, POST /families) are unaffected — the interceptor is
 * a no-op when the header is absent.
 */
@Configuration
@RequiredArgsConstructor
public class WebMvcConfig implements WebMvcConfigurer {

    private static final int ABSOLUTE_MAX_PAGE_SIZE = 200;

    private final FamilyContextInterceptor familyContextInterceptor;

    @Value("${app.media.upload-dir:uploads/media}")
    private String mediaUploadDir;

    @Value("${app.media.storage-provider:filesystem}")
    private String mediaStorageProvider;

    @Value("${app.api.pagination.max-page-size:100}")
    private int configuredMaxPageSize;

    @Bean
    public PageableHandlerMethodArgumentResolverCustomizer pageableCustomizer() {
        int maxPageSize = Math.max(1, Math.min(configuredMaxPageSize, ABSOLUTE_MAX_PAGE_SIZE));
        return (PageableHandlerMethodArgumentResolver resolver) -> resolver.setMaxPageSize(maxPageSize);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(familyContextInterceptor)
                // Apply to all family-related API routes and health data routes
                .addPathPatterns(
                        "/families/**",
                        "/health-profiles/**",
                        "/medications/**",
                        "/medication-logs/**",
                        "/cabinets/**",
                        "/appointments/**",
                        "/vaccination-records/**",
                        "/growth-records/**",
                        "/chat/**",
                        "/agent/**",
                        "/action-drafts/**"
                )
                // Exclude the list endpoints that don't require an active family context
                .excludePathPatterns(
                        "/families/my-list",
                        "/families/join-by-code",
                        "/families/join-by-qr",
                        "/auth/**"
                );
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // Blob-backed deployments must proxy article assets through MediaController.
        // This keeps blob containers private while preserving their existing public URL.
        if ("azure-blob".equalsIgnoreCase(mediaStorageProvider)) {
            return;
        }
        String mediaLocation = Path.of(mediaUploadDir).toAbsolutePath().normalize().toUri().toString();
        if (!mediaLocation.endsWith("/")) {
            mediaLocation = mediaLocation + "/";
        }
        registry.addResourceHandler("/media/files/articles/**")
                .addResourceLocations(mediaLocation);
    }
}
