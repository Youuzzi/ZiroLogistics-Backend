# CAP-010 follow-up: authenticated password-change HTTP contract

Date: 2026-12-03

## Added controller-level evidence

The password-change HTTP slice now covers:
- Anonymous requests are rejected with HTTP 401.
- A validated WMS access JWT converted to a WMS authenticated principal can invoke password change and receives HTTP 204.
- Invalid request fields are rejected with HTTP 400 before the password-management service is called.
- The route remains registered when anonymous authentication endpoints are disabled.

## Evidence boundary

The authenticated success case verifies controller-to-service delegation and the HTTP response. It does not prove password verification, hashing, credential-version increment, token revocation, or persistence; those remain service and database integration concerns.
