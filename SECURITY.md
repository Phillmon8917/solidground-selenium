# Security policy

## Supported versions

| Version | Supported |
| --- | --- |
| 2.x | Yes |
| 1.x | No. Please upgrade (see MIGRATION.md) |

## Reporting a vulnerability

Please don't open a public issue. Report it privately through GitHub:
**Security → Report a vulnerability** on this repository. Include the version, the steps to reproduce, and the
impact you expect.

You'll get a reply within 7 days. Confirmed issues are fixed in a patch release and credited in the changelog
unless you ask otherwise.

## How the project stays secure

- Every push runs OWASP Dependency-Check (the build fails on CVSS 7+) and CodeQL.
- Dependabot proposes dependency and GitHub Actions updates weekly.
- Heavy libraries are optional and Selenium is `provided`, so users control and patch those versions themselves.
