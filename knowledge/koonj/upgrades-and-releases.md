---
title: Koonj upgrades and releases
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/operations/upgrades
---

# Koonj upgrades and releases

## Releases

Source: https://www.appsthatmatter.uk/releases/

| Version | Date | Highlights |
| --- | --- | --- |
| 0.1.1 | 2026-12-08 | Refreshed console; archive and recall jobs count selected files before starting, so progress and totals are right from the start; CLI release bundle for both x64 and ARM (including Apple Silicon) |
| 0.1.0 | 2026-11-30 | First release: catalog, archive with Copy or Purge to S3 (including Glacier classes), recall, transparent recall over FUSE, SHA-256 integrity checks, koonj CLI for macOS, Linux and Windows |

Features marked in the documentation as "later than 0.1.1", such as installable storage connectors and HTTPS served by Koonj, need a newer release than 0.1.1.

## Upgrade with the koonj CLI

Source: https://koonj-docs.appsthatmatter.uk/operations/upgrades

```bash
koonj upgrade                   # latest release this CLI supports
koonj upgrade --release <version>
```

The upgrade backs up, downloads and verifies the new release, merges `.env` (keeping the customer's changes and secrets), pulls images and restarts. If the new release doesn't start, it offers to roll back.

An upgraded install keeps its HTTP or HTTPS settings and certificates. Each CLI version supports a range of Koonj releases: if a release is too new, update the CLI first by running the install script again.

To move from 0.1.0 to 0.1.1: `koonj upgrade`.

## Upgrade a Docker Compose deployment

Source: https://koonj-docs.appsthatmatter.uk/operations/upgrades

1. Read the release notes and the deployment guide shipped with the new version.
2. Stop accepting jobs and let active transfers finish. Back up PostgreSQL and the configuration needed to recover storage credentials (including wrapping keys).
3. Test the upgrade on a restored copy of the database if possible.
4. Stop the API and workers.
5. Extract the new release. Copy `.env` and any certificate files into the new `docker/` directory, and add new settings from the new `.env.example`.
6. Start a single API instance first so the database is updated, then the workers.
7. Check project access and run a representative scan, archive and recall.

## Upgrading from 0.1.1 or earlier

Source: https://koonj-docs.appsthatmatter.uk/operations/upgrades

HTTPS stays optional, and an upgraded deployment keeps serving HTTP. Check:

- **HTTP storage endpoints:** Compose now reads `KOONJ_STORAGE_ALLOW_INSECURE_ENDPOINTS` from `.env` (usually `false`). Existing connections keep working, but set it to `true` before adding or editing a connection with an HTTP endpoint.
- **TLS proxies:** set `KOONJ_TRUSTED_PROXIES` to the proxy's address so Koonj knows requests arrived over HTTPS.
- **Connectors:** Koonj installs the `s3` and `smb` connectors automatically if existing connections use them.

## Back up

Source: https://koonj-docs.appsthatmatter.uk/faq

Back up the Koonj and Keycloak databases, the configuration and the storage wrapping keys. With the CLI: `koonj backup` (and `koonj restore` to restore). Without the wrapping key, saved storage credentials can't be decrypted after a restore.
