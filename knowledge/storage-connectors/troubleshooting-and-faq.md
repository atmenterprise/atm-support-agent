---
title: Storage connectors troubleshooting and FAQ
versions: [0.1.0, 0.1.1]
source: https://www.appsthatmatter.uk/storage-connectors/
---

# Storage connectors troubleshooting and FAQ

## Maven can't download the artifacts (401 or 403)

Source: https://github.com/atmenterprise/storage-connectors

GitHub Packages needs a token even for public packages. Check that:

- the token has the `read:packages` scope and hasn't expired;
- `~/.m2/settings.xml` has a `<server>` whose `<id>` matches the repository `<id>` in `pom.xml` (`github-storage-connectors`);
- the `GITHUB_TOKEN` environment variable is set if `settings.xml` reads it from there.

Bundles for Koonj don't need a token: they download from GitHub releases with no sign-in.

## Signature verification fails

Source: https://github.com/atmenterprise/storage-connectors

Make sure the bundle, `release-keys.pub` and the verification tool all come from the same release, and that the bundle wasn't unzipped or modified. A bundle signed by a key that isn't trusted is rejected. In Koonj, the release key must be set as a trusted key on the API and every worker.

## Java version errors

Source: https://github.com/atmenterprise/storage-connectors

Connectors and the verification tool need Java 21 or newer.

## Reading an archived object fails with COLD_STORAGE

Source: https://github.com/atmenterprise/storage-connectors

The object is in a cold tier (for example S3 Glacier or the Azure Archive tier) and must be restored or rehydrated by the provider first. The `s3` connector supports Glacier restore; `azure-blob` supports Archive-tier rehydration. Retry when the provider has finished.

## Where do I get the Maven artifacts?

Source: https://www.appsthatmatter.uk/storage-connectors/

From GitHub Packages, with a token that has the `read:packages` scope. The signed bundles download from GitHub releases with no sign-in.

## Can I write my own connector?

Source: https://www.appsthatmatter.uk/storage-connectors/

Yes. Connectors are written against the public `storage-connector-api` and must pass the conformance tests. Contributions are welcome; the repository's contributing guide explains how. This is development work, not a support task: point developers to https://github.com/atmenterprise/storage-connectors.

## What licence are they under?

Source: https://www.appsthatmatter.uk/storage-connectors/

The GNU General Public License version 2. Customers should check what it means for their application before depending on the connectors.

## Reporting a problem

Source: https://github.com/atmenterprise/storage-connectors

Collect the connector and its version, the storage type and preset, the Java version, how it's used (in Koonj, or as a library) and the full error with its `reason()` or stack trace, with credentials and account identifiers removed. Issues go to https://github.com/atmenterprise/storage-connectors/issues. Security vulnerabilities must be reported privately to Apps That Matter.
