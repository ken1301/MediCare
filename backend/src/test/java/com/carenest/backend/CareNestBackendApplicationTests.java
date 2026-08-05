package com.carenest.backend;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Smoke test: Kiểm tra Spring ApplicationContext khởi tạo thành công.
 */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:carenest;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.data.redis.repositories.enabled=false",
        "app.jwt.secret=test-secret-that-is-long-enough-for-hmac-signing"
})
class CareNestBackendApplicationTests {

    @Test
    void contextLoads() {
        // Nếu test này pass → Spring Boot đã khởi tạo đúng tất cả Bean
    }
}
