package com.medicare.backend.config.database;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "app.seed.qa-demo")
public class QaDemoSeedProperties {

    private boolean enabled = false;
    private boolean resetSyntheticPasswords = false;
    private String defaultPassword = "";
    private String adminEmail = "admin@medicare.com";
    private String patientPrimaryEmail = "anhkhoa.vv@gmail.com";
    private String patientSecondaryEmail = "family@rn-local.example.test";
    private String doctorPediatricEmail = "bacsinhikhoa@gmail.com";
    private String doctorGeneralEmail = "bacsidakhoa@gmail.com";
    private String moderatorEmail = "qa.moderator@gmail.com";
    private String adminFullName = "MediCare Admin";
    private String patientPrimaryFullName = "Khoa Vu";
    private String patientSecondaryFullName = "Tuan Kiet";
    private String doctorPediatricFullName = "Bác sĩ Nhi Khoa";
    private String doctorGeneralFullName = "Bác sĩ Đa Khoa";
    private String moderatorFullName = "QA Moderator";
    private boolean rnClosureFixturesEnabled = false;
    private int rnClosureLargeNotificationCount = 120;

    public String requireDefaultPassword() {
        if (defaultPassword == null || defaultPassword.isBlank()) {
            throw new IllegalStateException("Missing required seed property: app.seed.qa-demo.default-password");
        }
        return defaultPassword.trim();
    }

    public boolean shouldResetSyntheticPassword(String email) {
        return resetSyntheticPasswords
                && email != null
                && email.trim().toLowerCase(Locale.ROOT).endsWith("@rn-local.example.test");
    }
}
