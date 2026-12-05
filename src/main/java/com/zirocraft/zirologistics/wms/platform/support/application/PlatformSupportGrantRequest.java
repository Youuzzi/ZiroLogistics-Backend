package com.zirocraft.zirologistics.wms.platform.support.application;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.Set;

/** Request data excludes requester identity; it is resolved from platform authentication. */
public record PlatformSupportGrantRequest(
        @NotBlank String tenantPublicId,
        @NotBlank @Size(min = 20, max = 500) String purpose,
        @NotBlank String operationRef,
        @NotNull Instant startsAt,
        @NotNull Instant expiresAt,
        @NotEmpty Set<PlatformSupportScope> scopes) {
}
