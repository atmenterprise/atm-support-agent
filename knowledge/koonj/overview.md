---
title: Koonj overview and core concepts
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/
---

# Koonj overview and core concepts

## What Koonj is

Source: https://koonj-docs.appsthatmatter.uk/

Koonj is an open-source, project-scoped data catalog and tiered storage archival platform. People use it to see what files they have, move cold data to object storage, and bring it back when they need it, with checksum verification and full lineage at every step.

Koonj is developed and maintained by Apps That Matter and licensed under GPL-2.0-only. Koonj and the koonj CLI are free.

What it does:

- **Catalog and explore:** scan mounted directories and S3 buckets, browse a hierarchical inventory, inspect checksums and lineage, and classify files as `HOT`, `WARM` or `COLD`.
- **Archive and recall:** copy or move files to S3-compatible storage and restore them later. Transfers support pause, resume, stop and retry.
- **Transparent recall:** open archived files from Windows Explorer, macOS Finder or Linux through a FUSE gateway, with an optional SMB share.
- **Projects and access control:** isolate data per project, invite members by email, and sign in through Keycloak with OIDC, SAML or social providers.
- **Notifications:** job and quota alerts through SMTP email, Slack, Microsoft Teams and signed webhooks.
- **Automation and AI:** a REST API, and a built-in MCP server for AI assistants such as Claude Desktop and Cursor.

## Who uses which part

Source: https://koonj-docs.appsthatmatter.uk/

| Person | Typical tasks | Start with |
| --- | --- | --- |
| User | Browse the catalog, run archives and recalls | Using the console |
| Project administrator | Members, storage connections, alerts | Administration |
| Operator | Install, configure and run Koonj | Installation, configuration |
| Developer | REST API, MCP agents | API and MCP |

## Supported storage

Source: https://koonj-docs.appsthatmatter.uk/

| Type | Providers |
| --- | --- |
| Mounted file storage | Local directories, NAS mounts, and SMB/CIFS shares mounted on the host |
| Object storage | Amazon S3, MinIO, RustFS, Scality, LocalStack and other S3-compatible endpoints |
| More storage, with installable connectors | Google Cloud Storage, Azure Blob Storage, ADLS Gen2, SharePoint, OneDrive, Google Drive, Databricks and HDFS |

Installable connectors need a Koonj release **later than 0.1.1**. They are downloaded from the storage connector catalog at https://storage-connectors.appsthatmatter.uk.

## Projects

Source: https://koonj-docs.appsthatmatter.uk/concepts

A **project** is an isolated workspace. Each project has its own storage connections, catalog, transfer jobs, integrations and temperature policy.

- Every account gets a private **personal project**.
- Administrators can create more projects and invite members by email.
- The transparent recall gateway uses **Default project** unless configured otherwise.
- Projects can't see each other's data. For physical separation, use different mount roots, buckets or prefixes per project.

## Roles and permissions

Source: https://koonj-docs.appsthatmatter.uk/concepts

Accounts get one or more roles in Keycloak. Koonj combines the grants from all of them, and still checks project membership.

| Role | Default access |
| --- | --- |
| `KOONJ_ADMIN` | Everything, including projects, storage administration, job controls, permissions and **Purge**. Fixed. |
| `KOONJ_OPERATOR` | Catalog, scan, archive with **Copy**, recall, Activity log, job controls for their own jobs, Storage status |
| `KOONJ_VIEWER` | Home and read-only Catalog |

Administrators can change the Operator and Viewer grants under **Administration → Permissions**. The REST API, API keys and MCP tools apply the same checks.

## Storage connections

Source: https://koonj-docs.appsthatmatter.uk/concepts

A **storage connection** registers a location Koonj can read from or write to.

| Field | Meaning |
| --- | --- |
| Provider | `LOCAL`, `NAS`, `SMB`, `AWS_S3`, `MINIO`, `RUSTFS`, `SCALITY` or `CUSTOM_S3` (plus installed connectors on later releases) |
| Role | **Source** supplies files, **Target** receives them, **Both** allows either |
| Base path or bucket | The root of the connection. An S3 prefix acts as the root, and catalog paths are relative to it. |
| Authentication | How Koonj reaches the storage |

Mounted paths must be visible to Koonj at the same location. In the Docker deployment that location is under `/mnt/koonj`.

## Catalog, temperature and storage state

Source: https://koonj-docs.appsthatmatter.uk/concepts

- The **catalog** is Koonj's inventory of files and folders. A **scan** records each file's path, size, timestamps and attributes. Scans don't copy file contents.
- Files can carry tags and name-value properties.
- **Temperature** (`HOT`, `WARM`, `COLD`) is based on when a file was last modified. Each project sets its own thresholds under **Management → Rules & policies → File temperature**. Temperature helps decide what to archive; it never moves files by itself.
- **Storage state** shows where a file's contents live, such as only on the source (`LOCAL_ONLY`) or archived, for example **Archived · Copy**.

## Transfers: archive and recall

Source: https://koonj-docs.appsthatmatter.uk/concepts

| Operation | Direction | What happens |
| --- | --- | --- |
| Archive with **Copy** | Mounted → S3 | Koonj uploads and verifies the file and leaves the original in place |
| Archive with **Purge** | Mounted → S3 | Koonj uploads and verifies the file, then replaces the source with an **archive link** to free disk space. Needs the `TRANSFER_PURGE` permission (administrators only by default). |
| Recall | S3 → Mounted | Koonj downloads, verifies and writes the file to the destination. Optionally removes the S3 copy after a verified restore. |
| Interactive recall | S3 → Mounted | The recall gateway asks for a high-priority recall when someone opens an archive link |

An S3 **storage class**, such as `STANDARD`, is chosen when archiving. Cold classes such as Glacier Flexible Retrieval and Deep Archive need a provider restore before Koonj can read the object.

## Archive links

Source: https://koonj-docs.appsthatmatter.uk/concepts

With **Purge**, Koonj replaces the source file with a small link whose target looks like `koonj-ref:/<uuid>`. The catalog shows it as `koonj-ref://<uuid>` with a local footprint of `0 B`. The transparent recall gateway presents these links as normal files and recalls the contents on first read.

## Path reservations and the 409 error

Source: https://koonj-docs.appsthatmatter.uk/concepts

When a job is accepted, Koonj reserves the selected paths. A folder reserves everything under it. A second job that overlaps an active reservation is rejected with HTTP `409`. Archive and recall can run at the same time on paths that don't overlap.

## Job lifecycle

Source: https://koonj-docs.appsthatmatter.uk/concepts

Jobs move through queued, running and finished states. A finished job is completed, partially failed (`PARTIAL_FAILURE`) or failed (`FAILED`). Depending on job state and permissions, a job can be paused, resumed, stopped or restarted. Pause and stop take effect at the next safe checkpoint, after files in progress finish.

## Lineage and checksums

Source: https://koonj-docs.appsthatmatter.uk/concepts

Every transfer is recorded in the file's **lineage**: source, destination, job ID and SHA-256 checksums for both sides. The console marks a transfer **Verified** when they match. A folder checksum report can be exported as CSV. Purge only replaces a source file after a verified archive.

## Integrations

Source: https://koonj-docs.appsthatmatter.uk/concepts

- **REST API** under `/api/v1` covers every console operation. OpenAPI is at `/v3/api-docs` and Swagger UI at `/swagger-ui/start`. Each request is scoped to a project with the `X-Koonj-Project` header.
- **MCP server** for AI assistants and agents, using a personal access token within the owner's permissions.
- **koonj CLI** installs and operates a deployment on one machine.

## High-level architecture

Source: https://koonj-docs.appsthatmatter.uk/architecture

Koonj runs as a set of containers, usually with Docker Compose:

- a **web console** and **API**, which handle requests from browsers, scripts and AI assistants;
- **workers** that do the slow work: scanning storage, moving file contents and sending notifications;
- **Keycloak** for sign-in, **PostgreSQL** for data and **RabbitMQ** for queued work;
- an optional **FUSE gateway** and **SMB share** for transparent recall, and optional **OpenObserve** for logs and metrics.

The koonj CLI installs and runs this stack on one machine. Container images are published for `linux/amd64` and `linux/arm64`.
