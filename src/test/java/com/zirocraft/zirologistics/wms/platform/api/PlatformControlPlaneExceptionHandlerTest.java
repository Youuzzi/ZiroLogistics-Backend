package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleRejectedException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlatformControlPlaneExceptionHandlerTest {

    private final PlatformControlPlaneExceptionHandler handler = new PlatformControlPlaneExceptionHandler();

    @Test
    void lifecycleStateAndIdempotencyConflictsReturnConflictEnvelope() {
        var lifecycle = handler.stateConflict(
                new WmsTenantLifecycleRejectedException("Tenant lifecycle operation was rejected"));
        var duplicate = handler.stateConflict(new DuplicateKeyException("duplicate operation reference"));

        assertEquals(HttpStatus.CONFLICT, lifecycle.getStatusCode());
        assertEquals("CONFLICT", lifecycle.getBody().code());
        assertEquals(HttpStatus.CONFLICT, duplicate.getStatusCode());
        assertEquals("CONFLICT", duplicate.getBody().code());
    }

    @Test
    void malformedHttpPayloadReturnsBadRequestEnvelope() {
        var response = handler.malformedHttpRequest(
                new HttpMessageNotReadableException("invalid JSON"));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("INVALID_REQUEST", response.getBody().code());
    }

    @Test
    void missingPlatformResourceReturnsGenericNotFoundEnvelope() {
        var response = handler.notFound(new PlatformControlPlaneResourceNotFoundException());

        assertEquals(HttpStatus.NOT_FOUND, response.getStatusCode());
        assertEquals("NOT_FOUND", response.getBody().code());
        assertEquals("The requested resource was not found.", response.getBody().message());
    }
}
