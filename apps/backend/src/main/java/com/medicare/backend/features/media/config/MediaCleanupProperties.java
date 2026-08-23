package com.medicare.backend.features.media.config;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

@Component
@ConfigurationProperties(prefix = "app.media.cleanup")
@Validated
public class MediaCleanupProperties {

    private boolean enabled = true;

    @NotBlank
    private String cron = "0 0 * * * *";

    @Min(1)
    @Max(1000)
    private int batchSize = 100;

    @Min(1)
    @Max(8760)
    private int stagedRetentionHours = 24;

    @Min(1)
    @Max(3650)
    private int rejectedVerificationRetentionDays = 30;

    @Min(1)
    @Max(20)
    private int maxCleanupAttempts = 5;

    @Min(1)
    @Max(1440)
    private int retryDelayMinutes = 15;

    public MediaCleanupProperties() {
    }

    public MediaCleanupProperties(boolean enabled, String cron, int batchSize, int stagedRetentionHours, int rejectedVerificationRetentionDays) {
        this.enabled = enabled;
        this.cron = cron;
        this.batchSize = batchSize;
        this.stagedRetentionHours = stagedRetentionHours;
        this.rejectedVerificationRetentionDays = rejectedVerificationRetentionDays;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getCron() {
        return cron;
    }

    public void setCron(String cron) {
        this.cron = cron;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public void setBatchSize(int batchSize) {
        this.batchSize = batchSize;
    }

    public int getStagedRetentionHours() {
        return stagedRetentionHours;
    }

    public void setStagedRetentionHours(int stagedRetentionHours) {
        this.stagedRetentionHours = stagedRetentionHours;
    }

    public int getRejectedVerificationRetentionDays() {
        return rejectedVerificationRetentionDays;
    }

    public void setRejectedVerificationRetentionDays(int rejectedVerificationRetentionDays) {
        this.rejectedVerificationRetentionDays = rejectedVerificationRetentionDays;
    }

    public int getMaxCleanupAttempts() {
        return maxCleanupAttempts;
    }

    public void setMaxCleanupAttempts(int maxCleanupAttempts) {
        this.maxCleanupAttempts = maxCleanupAttempts;
    }

    public int getRetryDelayMinutes() {
        return retryDelayMinutes;
    }

    public void setRetryDelayMinutes(int retryDelayMinutes) {
        this.retryDelayMinutes = retryDelayMinutes;
    }
}
