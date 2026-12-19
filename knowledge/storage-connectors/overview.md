---
title: Storage connectors overview
versions: [0.1.0, 0.1.1]
source: https://github.com/atmenterprise/storage-connectors
---

# Storage connectors overview

## What storage connectors are

Source: https://github.com/atmenterprise/storage-connectors

Storage connectors are installable, reusable Java connectors made by Apps That Matter. Each connector lists files and moves data for one kind of storage, behind one small common API. They can be used in two ways:

- **In a Java application**, as ordinary Maven dependencies.
- **In a host application such as Koonj**, which installs them at runtime from signed bundles.

Every connector passes the same conformance tests, so paths, writes, errors and access checks behave alike whichever storage is behind them. The public catalog of connectors and versions is at https://storage-connectors.appsthatmatter.uk.

Storage connectors need **Java 21 or newer** and are licensed under the **GNU GPL v2.0**.

## Available connectors

Source: https://github.com/atmenterprise/storage-connectors

| Connector | Storage | Presets | Archive role | Notes |
| --- | --- | --- | --- | --- |
| `local` | Local directories, NAS and NFS mounts | `local`, `nas`, `nfs` | Source | Built into Koonj |
| `smb` | SMB shares mounted on the host, or UNC paths on Windows | `smb` | Source | Behaves like `local` |
| `s3` | Amazon S3 and S3-compatible stores | `aws`, `minio`, `rustfs`, `scality`, `custom` | Target | Cold tiers with Glacier restore |
| `gcs` | Google Cloud Storage | `gcs` | Target | Resumable, checksum-checked uploads |
| `azure-blob` | Azure Blob Storage and ADLS Gen2 | `blob`, `adls-gen2` | Target | Archive-tier rehydration |
| `sharepoint` | SharePoint Online and OneDrive for Business | `sharepoint`, `onedrive` | Source and target | Through Microsoft Graph |
| `google-drive` | Google Drive folders and shared drives | `my-drive`, `shared-drive` | Source and target | Resumable, checksum-checked uploads |
| `databricks` | Unity Catalog volumes and DBFS | `volume`, `dbfs` | Source and target | Token or OAuth service principal |
| `hdfs` | HDFS through WebHDFS, HttpFS or Knox | `webhdfs`, `httpfs`, `knox` | Source and target | Kerberos (SPNEGO) |

Each connector has a guide covering its location, options, credentials, permissions and limits: https://github.com/atmenterprise/storage-connectors/tree/main/docs/connectors.

## Source and target

Source: https://www.appsthatmatter.uk/storage-connectors/

Files are archived **from a source to a target**, and recalled the other way. Local and SMB storage are sources, object stores (S3, GCS, Azure) are targets, and SharePoint, Google Drive, Databricks and HDFS can be both.

Note: in Koonj's own connector list, SharePoint, Google Drive, Databricks and HDFS are offered as archive targets.

## Do I need Koonj?

Source: https://www.appsthatmatter.uk/storage-connectors/

No. Each connector is an ordinary Java library. Koonj is the first host that installs them at runtime, but any Java 21 application can use them as Maven dependencies or load the signed bundles itself.

## Which Koonj version supports them?

Source: https://www.appsthatmatter.uk/storage-connectors/

A Koonj release **later than 0.1.1**. Administrators install connectors under **Administration → Connectors**, and each project enables the ones it needs. Installation steps are in the Koonj knowledge (storage and connectors).

## High-level design

Source: https://github.com/atmenterprise/storage-connectors

Each connector is shipped as a signed `.connector.zip` bundle and as a Maven artifact. A host verifies a bundle's signature against a trusted release key before using it, and loads each connector in isolation from the others. Connectors never see the host's wrapping keys or secret stores: the host passes them already-resolved credentials.

## Releases

Source: https://www.appsthatmatter.uk/releases/

| Version | Date | Highlights |
| --- | --- | --- |
| 0.1.1 | 2026-12-12 | New connectors: `sharepoint`, `google-drive`, `databricks`, `hdfs`. Provider icons in the catalog. |
| 0.1.0 | 2026-12-11 | First release: `local`, `smb`, `s3`, `gcs`, `azure-blob`; signed bundles and a signed catalog; public catalog page |

Releases are on GitHub: https://github.com/atmenterprise/storage-connectors/releases.
