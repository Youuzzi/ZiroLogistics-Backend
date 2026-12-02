# GitHub Actions pull-request trigger diagnostic

Date: 2026-12-03

## Purpose

This documentation-only pull request is an intentional, low-risk diagnostic to verify whether the repository's configured GitHub Actions workflows are dispatched for a newly opened pull request targeting `main`.

It does not modify application code, workflow definitions, repository settings, secrets, or branch protection.

## Expected workflow dispatch

The current workflow definitions on `main` declare `pull_request` events targeting `main` for:

- Backend CI (`.github/workflows/ci.yml`)
- CodeQL Security Analysis (`.github/workflows/codeql.yml`)
- Authenticated WMS API DAST (`.github/workflows/wms-dast-authenticated.yml`)

The Backend CI workflow has a documentation-only validation path. A successful dispatch may therefore run `git diff --check` and skip the full Maven regression suite for this PR. This is expected and is not equivalent to a skipped workflow dispatch.

## Diagnostic interpretation

- If all three workflows appear for this PR, the repository can dispatch these pull-request workflows; missing runs on other PRs should be investigated against their event, repository settings, workflow state, and exact head/base SHAs.
- If one or more workflows do not appear, inspect Actions enablement, workflow-file validity on the base branch, event filters, repository or organization policy, and the Actions run history before changing workflow definitions.
- A workflow run appearing is evidence of dispatch only. Its conclusion must be evaluated separately.

## Cleanup

This diagnostic PR should be closed after its dispatch behavior is recorded. The documentation may remain as an audit record if useful; no application behavior depends on it.
