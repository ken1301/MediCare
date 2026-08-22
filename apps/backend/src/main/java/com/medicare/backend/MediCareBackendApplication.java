package com.medicare.backend;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * MediCare Backend - Entry Point
 *
 * Ứng dụng quản lý sức khỏe gia đình.
 * - @SpringBootApplication: Bật auto-config, component scan, configuration
 * - @EnableScheduling: Cho phép chạy Cronjob (@Scheduled) nhắc thuốc, lịch khám
 */
@SpringBootApplication(excludeName = {"org.springframework.ai.autoconfigure.vertexai.gemini.VertexAiGeminiAutoConfiguration"})
@EnableScheduling
@EnableCaching
public class MediCareBackendApplication {

    public static void main(String[] args) {
        SpringApplication.run(MediCareBackendApplication.class, args);
    }
}
