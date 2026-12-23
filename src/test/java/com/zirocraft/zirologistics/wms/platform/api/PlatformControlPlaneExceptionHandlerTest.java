package com.zirocraft.zirologistics.wms.platform.api;

import com.zirocraft.zirologistics.wms.tenancy.application.WmsTenantLifecycleRejectedException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpInputMessage;
import org.springframework.http.HttpStatus;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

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
                new HttpMessageNotReadableException("invalid JSON", mock(HttpInputMessage.class)));

        assertEquals(HttpStatus.BAD_REQUEST, response.getStatusCode());
        assertEquals("INVALID_REQUEST", response.getBody().code());
    }

    @Test
    void unexpectedFailureReturnsNonDisclosingInternalErrorWithCorrelationId() {
        var response = handler.internalError(new IllegalStateException("jdbc:mysql://internal/private"));

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("INTERNAL_ERROR", response.getBody().code());
        assertEquals("The request could not be completed.", response.getBody().message());
        org.junit.jupiter.api.Assertions.assertNotNull(response.getBody().correlationId());
        org.junit.jupiter.api.Assertions.assertFalse(response.getBody().correlationId().isBlank());
        org.junit.jupiter.api.Assertions.assertFalse(response.getBody().message().contains("private"));
    }

    @Test
    void mvcBindingAndContentFailuresHaveSpecificSafeStatuses() {
        var invalid = handler.invalidRequest(
                new MethodArgumentTypeMismatchException("bad", Integer.class, "page", null, null));
        var unsupportedMedia = handler.unsupportedMediaType(
                new HttpMediaTypeNotSupportedException("text/plain"));
        var unsupportedMethod = handler.methodNotAllowed(
                new HttpRequestMethodNotSupportedException("TRACE"));

        assertEquals(HttpStatus.BAD_REQUEST, invalid.getStatusCode());
        assertEquals("INVALID_REQUEST", invalid.getBody().code());
        assertEquals(HttpStatus.UNSUPPORTED_MEDIA_TYPE, unsupportedMedia.getStatusCode());
        assertEquals("UNSUPPORTED_MEDIA_TYPE", unsupportedMedia.getBody().code());
        assertEquals(HttpStatus.METHOD_NOT_ALLOWED, unsupportedMethod.getStatusCode());
        assertEquals("METHOD_NOT_ALLOWED", unsupportedMethod.getBody().code());
    }

}
