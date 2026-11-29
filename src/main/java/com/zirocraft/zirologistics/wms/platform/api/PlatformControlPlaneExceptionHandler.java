package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.platform.identity.application.PlatformOperatorRoleAdministrationRejectedException;
import com.zirocraft.zirologistics.wms.platform.api.PlatformControlPlaneResourceNotFoundException;
import com.zirocraft.zirologistics.wms.platform.support.application.PlatformSupportGrantRejectedException;
import com.zirocraft.zirologistics.wms.platform.tenancy.application.PlatformTenantLifecycleAccessDeniedException;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.util.UUID;

/** Safe error mapping for the versioned platform control-plane API. */
@RestControllerAdvice(assignableTypes = PlatformControlPlaneController.class)
@Profile("wms")
public class PlatformControlPlaneExceptionHandler {

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<ApiError> invalidRequest(IllegalArgumentException failure) {
        return response(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "The request is invalid.");
    }

    @ExceptionHandler({
            AccessDeniedException.class,
            PlatformOperatorRoleAdministrationRejectedException.class,
            PlatformSupportGrantRejectedException.class,
            PlatformTenantLifecycleAccessDeniedException.class
    })
    public ResponseEntity<ApiError> forbidden(RuntimeException failure) {
        return response(HttpStatus.FORBIDDEN, "FORBIDDEN", "The operation is not authorized.");
    }

    @ExceptionHandler(PlatformControlPlaneResourceNotFoundException.class)
    public ResponseEntity<ApiError> notFound(PlatformControlPlaneResourceNotFoundException failure) {
        return response(HttpStatus.NOT_FOUND, "NOT_FOUND", "The requested resource was not found.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ResponseEntity<ApiError> persistenceFailure(DataAccessException failure) {
        return response(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "The request could not be completed.");
    }

    private static ResponseEntity<ApiError> response(HttpStatus status, String code, String message) {
        return ResponseEntity.status(status).body(new ApiError(code, message, UUID.randomUUID().toString()));
    }

    public record ApiError(String code, String message, String correlationId) { }
}
