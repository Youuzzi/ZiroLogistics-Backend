package com.zirocraft.zirologistics.wms.platform.identity.infrastructure.config;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/** Required deployment policy and dedicated secret for platform login throttling. */
@Validated
@ConfigurationProperties(prefix = "platform.security.login-throttle")
public class PlatformLoginThrottleProperties {
    @NotBlank
    private String hmacKeyBase64;
    @Min(1)
    private int hmacKeyVersion;
    @NotNull
    private Duration sourceWindow;
    @Min(1)
    private int sourceMaximumRequests;
    @NotNull
    private Duration accountFailureWindow;
    @Min(1)
    private int accountFailureThreshold;
    @NotNull
    private Duration accountCooldown;

    public String getHmacKeyBase64() { return hmacKeyBase64; }
    public void setHmacKeyBase64(String value) { hmacKeyBase64 = value; }
    public int getHmacKeyVersion() { return hmacKeyVersion; }
    public void setHmacKeyVersion(int value) { hmacKeyVersion = value; }
    public Duration getSourceWindow() { return sourceWindow; }
    public void setSourceWindow(Duration value) { sourceWindow = value; }
    public int getSourceMaximumRequests() { return sourceMaximumRequests; }
    public void setSourceMaximumRequests(int value) { sourceMaximumRequests = value; }
    public Duration getAccountFailureWindow() { return accountFailureWindow; }
    public void setAccountFailureWindow(Duration value) { accountFailureWindow = value; }
    public int getAccountFailureThreshold() { return accountFailureThreshold; }
    public void setAccountFailureThreshold(int value) { accountFailureThreshold = value; }
    public Duration getAccountCooldown() { return accountCooldown; }
    public void setAccountCooldown(Duration value) { accountCooldown = value; }
}
