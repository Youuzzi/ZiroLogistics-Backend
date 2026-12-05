# PR #548 — WMS HTTP 405 error contract follow-up

**Date:** 2026-12-05  
**Scope:** WMS HTTP error mapping and route-level regression evidence  
**Status:** Implementation updated; required CI rerun pending

## Finding

The WMS `@RestControllerAdvice` previously had no explicit `HttpRequestMethodNotSupportedException` mapping. Unsupported HTTP methods could fall through to the generic error path instead of returning the correct 405 contract.

## Implementation

PR #548 adds an explicit mapping to HTTP 405 with the stable, non-disclosing envelope:

- code: `METHOD_NOT_ALLOWED`
- message: `The request method is not supported for this resource`

## CI root cause and correction

The first Backend CI run failed one assertion in `WmsApiErrorContractTest`. Standalone MockMvc produced HTTP 405 with an empty body for a method-mismatch exception raised during handler mapping. The test harness did not expose the controller-advice body on that dispatch, so the JSON-path assertion was not valid evidence for the production WMS route.

The correction:
1. Retains a standalone test for the 405 status only.
2. Adds `WmsAuthenticationControllerHttpTest.unsupportedMethodReturnsStable405ErrorEnvelopeThroughWmsSecurityAndMvc`, which authenticates a WMS principal, traverses the actual WMS security filter chain and MVC controller mapping, then asserts status 405 and the exact stable error envelope.

This is a test-harness correction grounded in the observed CI failure, not a blind rerun.

## Remaining verification

- Backend CI must pass on the updated PR head.
- CodeQL and authenticated WMS API DAST passed on the previous PR head and must be green for the current head.
- Platform advice precedence is tracked separately in PR #549.
- Do not mark CAP010-F05 or P1.3 complete from this focused route test alone.
