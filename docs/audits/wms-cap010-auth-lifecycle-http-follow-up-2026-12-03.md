# CAP-010 follow-up: authentication lifecycle HTTP contracts

Date: 2026-12-03

## Added controller-level evidence

The focused MockMvc follow-up adds direct assertions for three public WMS authentication lifecycle routes:

- `POST /api/wms/v1/auth/password-resets`: delegates the opaque action token and new password, then returns HTTP 204.
- `POST /api/wms/v1/auth/email-verification-requests`: returns the generic accepted response without exposing account state.
- `POST /api/wms/v1/auth/email-verifications`: delegates the opaque action token, then returns HTTP 204.

## Evidence boundary

These tests establish controller/HTTP delegation and response contracts only. They do not prove token issuance, email delivery, expiry, replay resistance, password persistence, or email-verification persistence. Those remain separate service and integration-test responsibilities.

No production authentication, token, password, email, schema, or security behavior is changed.
