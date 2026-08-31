# Security Policy

## Supported Versions

Security fixes are applied to the `main` branch and the latest published release. Older
versions may not receive fixes; upgrade before reporting a regression against an old
build.

## Reporting a Vulnerability

Please do not open a public issue for a suspected vulnerability. Use GitHub's private
vulnerability reporting or a private security advisory for this repository. Include a
clear description, affected commit or release, reproduction steps using synthetic data,
and the impact you observed. Do not include real health information, credentials, tokens,
database dumps, or private user data in the report.

If private vulnerability reporting is unavailable, contact the repository owner through
GitHub and request a private security channel. Avoid sending secrets in a public comment.

## Scope

Reports involving authentication, authorization, family or profile data isolation, AI/OCR
service boundaries, file uploads, secret handling, dependency vulnerabilities, container
hardening, and release automation are in scope. Questions about ordinary bugs should use
the regular issue tracker without sensitive details.

## Safe Development Rules

- Keep `.env`, deployment credentials, API keys, tokens, dumps, and user-owned uploads out
  of Git. Commit only sanitized examples such as `.env.example`.
- Reproduce health-data issues with synthetic or redacted records only.
- Do not weaken CI secret scanning, dependency checks, image scanning, or authentication
  gates to make a build pass.
- Release artifacts must come from a reviewed commit and must not contain operational
  data or internal audit material.