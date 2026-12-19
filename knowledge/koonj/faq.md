---
title: Koonj FAQ
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/faq
---

# Koonj FAQ

## Is Koonj free?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes. Koonj and the koonj CLI are open source under the GNU General Public License version 2 only (GPL-2.0-only). For deployment help, custom integrations or a support agreement, contact Apps That Matter.

## What does the name mean?

Source: https://koonj-docs.appsthatmatter.uk/faq

Koonj is a faithful messenger that carries things across great distances and reliably returns home, as Koonj carries files to archive storage and brings them back.

## Does Koonj copy my files when it scans?

Source: https://koonj-docs.appsthatmatter.uk/faq

No. A scan records metadata (path, size, timestamps, attributes). File contents move only during an archive or a recall.

## What's the difference between Copy and Purge?

Source: https://koonj-docs.appsthatmatter.uk/faq

**Copy** uploads and verifies the file and leaves the original. **Purge** also replaces the verified source with a small archive link to free disk space. Purge needs the `TRANSFER_PURGE` permission, which only administrators have by default.

## How does Koonj know a file arrived intact?

Source: https://koonj-docs.appsthatmatter.uk/faq

Koonj computes SHA-256 checksums on both sides of every transfer and records them in the file's lineage. A transfer is marked **Verified** when they match. Purge only replaces the source after a verified archive.

## Can I archive to Glacier?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes: choose the storage class when archiving. Glacier Flexible Retrieval and Deep Archive objects must be restored by the provider before Koonj can read them. Koonj starts the restore for interactive recalls and reports the estimate. The connection needs `s3:RestoreObject`.

## What's the largest file Koonj can archive?

Source: https://koonj-docs.appsthatmatter.uk/faq

Up to 625 GiB per object (multipart uploads), subject to the storage provider's limits.

## Can people open archived files without the console?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes. The transparent recall gateway shows archive links as normal files over FUSE and SMB; opening a file recalls it. On a workstation, `koonj mount` does the same.

## Which storage is supported, and where do I get connectors?

Source: https://koonj-docs.appsthatmatter.uk/faq

Mounted storage (local, NAS, SMB/CIFS mounted on the host) and S3-compatible storage (Amazon S3, MinIO, RustFS, Scality, LocalStack and others). Releases later than 0.1.1 also reach Google Cloud Storage, Azure, SharePoint, Google Drive, Databricks and HDFS through installable connectors from https://storage-connectors.appsthatmatter.uk, installed under **Administration → Connectors**.

## What's the fastest way to try Koonj? CLI or Docker Compose?

Source: https://koonj-docs.appsthatmatter.uk/faq

Install the koonj CLI and run `koonj install`; Docker is the only prerequisite. Use the CLI for a laptop or single server. Use the Docker Compose deployment for cloud workload identity or full control.

## Does Koonj run on Apple Silicon, ARM or Windows?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes. Images are published for `linux/amd64` and `linux/arm64` (only the Samba image for the `smb` profile is amd64-only). On Windows, use Docker Desktop with WSL 2 and Linux containers; the FUSE and SMB gateways need a Linux host, so use `koonj mount` with WinFsp instead.

## Does the CLI support HTTPS?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes, with a certificate you provide, on releases later than 0.1.0. A TLS proxy in front of Koonj also works.

## How do users sign in?

Source: https://koonj-docs.appsthatmatter.uk/faq

Through Keycloak: local accounts, LDAP or Active Directory, external OIDC or SAML providers, and Google or GitHub sign-in.

## Why does a new account get the administrator role?

Source: https://koonj-docs.appsthatmatter.uk/faq

The realm's default group grants `KOONJ_ADMIN` to new registrations, which then administer their own private project. Change the default group or turn off self-registration in Keycloak if that doesn't suit the deployment.

## Can projects see each other's data?

Source: https://koonj-docs.appsthatmatter.uk/faq

No. Every request is scoped to one project. Use separate mount roots, buckets or prefixes for physical separation.

## How do I back up Koonj?

Source: https://koonj-docs.appsthatmatter.uk/faq

Back up the Koonj and Keycloak databases, the configuration, and the storage wrapping keys. With the CLI, run `koonj backup`.

## Can I change the database password after installing?

Source: https://koonj-docs.appsthatmatter.uk/faq

Not by editing `.env`. PostgreSQL, Keycloak and RabbitMQ store their passwords in their data volumes. Change the password inside the service first, then update `.env` to match.

## Is there an API?

Source: https://koonj-docs.appsthatmatter.uk/faq

Yes. Everything in the console is available through the REST API under `/api/v1`, with OpenAPI at `/v3/api-docs` and Swagger UI at `/swagger-ui/start`.

## Does Koonj send my data to an AI provider?

Source: https://koonj-docs.appsthatmatter.uk/faq

Koonj doesn't call any AI service itself. If a user connects an AI assistant, the results of the tools it calls go to that assistant and its model provider.

## Which notification channels are supported?

Source: https://koonj-docs.appsthatmatter.uk/faq

SMTP email, generic signed webhooks, Slack and Microsoft Teams.
