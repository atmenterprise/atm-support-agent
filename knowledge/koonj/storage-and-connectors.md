---
title: Connecting storage to Koonj
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/guides/connect-storage
---

# Connecting storage to Koonj

## Add a storage connection

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

Open **Management → Storage connections → Add connection**. Enter a name, provider, path or bucket, and role. Click **Test Connection**, then **Save connection**. **Save stays disabled until a test succeeds.** Adding connections needs the `STORAGE_MANAGE` permission (administrators by default).

| Provider | Connection fields |
| --- | --- |
| Mounted filesystem | A path Koonj can access. In Docker, a container path under `/mnt/koonj`. |
| AWS S3 | Existing bucket and AWS region. Leave the endpoint blank and path-style access off. |
| MinIO, RustFS, Scality or Custom S3 | Existing bucket, HTTPS endpoint, region and authentication. Turn on path-style access if the provider needs it. |

| Role | Use |
| --- | --- |
| **Source** | Supplies files to scan and archive |
| **Target** | Receives archived files |
| **Both** | Either, where the provider allows it |

## Change or remove a connection

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

- To rotate credentials, edit the connection and enter new keys. Koonj tests them before saving.
- A connection's path or prefix is its root. To change the root of a cataloged location, register a new connection.
- A connection can be deleted only when no jobs or other records depend on it.

## Authentication methods

Source: https://koonj-docs.appsthatmatter.uk/configuration/storage-authentication

| Storage | Method | Notes |
| --- | --- | --- |
| Local, NAS, SMB/CIFS | Host identity | Register a path Koonj's services can read and write |
| AWS S3 in your own deployment | **AWS workload identity** | Uses the deployment's temporary credentials, such as an EC2 instance profile or ECS task role. No keys stored. |
| AWS S3 in someone else's account | **Assume AWS IAM role** | The bucket owner creates a role that trusts the Koonj deployment and requires the project's external ID |
| MinIO, RustFS, Scality, Custom S3 | **Encrypted access keys** or an **AWS Secrets Manager** reference | Prefer temporary sessions where supported |

Koonj prefers workload identity, so many deployments store no keys. Stored access keys are encrypted (AES-256-GCM) under an AWS KMS key or a local wrapping key, and are never returned through the API.

## Encrypted access keys need a wrapping key

Source: https://koonj-docs.appsthatmatter.uk/quickstart

A new install has no wrapping key, so **Encrypted access keys** can't be saved until one is configured (`KOONJ_STORAGE_KEY_PROVIDER` set to `aws-kms` or `local`, with its key settings, on the API and workers). For a test install with the CLI:

```bash
koonj config set KOONJ_STORAGE_LOCAL_ACTIVE_KEY v1 --no-apply
koonj config set KOONJ_STORAGE_LOCAL_KEYS "v1:$(openssl rand -base64 32)" --no-apply
koonj config set KOONJ_STORAGE_KEY_PROVIDER local
```

Keep a protected copy of the key. **Without it, Koonj can't decrypt saved credentials.** Include it in backups.

## Example: MinIO

Source: https://koonj-docs.appsthatmatter.uk/guides/connect-storage

Provider **MinIO**, the MinIO HTTPS endpoint, the bucket and a region. Turn on **Path-style access**. Use **Encrypted access keys** with a MinIO user limited to that bucket, or an AWS Secrets Manager reference. If MinIO uses a certificate from a private CA, add that CA to Koonj first.

## Example: Amazon S3 in production

Source: https://koonj-docs.appsthatmatter.uk/guides/connect-storage

On EC2 or ECS, give Koonj's API and transfer workers an IAM role, then add an **AWS S3** connection with **AWS workload identity**, the bucket and its region. Leave the endpoint empty and path-style access off. For a bucket in another AWS account, use **Assume AWS IAM role**.

## Example: LocalStack for testing

Source: https://koonj-docs.appsthatmatter.uk/guides/connect-storage

LocalStack lets people try Koonj without a cloud account. It uses HTTP, so the deployment must allow HTTP endpoints (`KOONJ_STORAGE_ALLOW_INSECURE_ENDPOINTS=true`) and have a wrapping key. Connection: provider **Custom S3**, endpoint `http://host.docker.internal:4566` on Docker Desktop, bucket `koonj-local-archive`, region `eu-west-2`, path-style access on, access key and secret `test`/`test`.

Use HTTP endpoints only in isolated test environments.

## Glacier and cold storage classes

Source: https://koonj-docs.appsthatmatter.uk/faq

Choose the storage class when archiving. Objects in Glacier Flexible Retrieval or Deep Archive must be restored by the provider before Koonj can read them. Koonj starts the restore for interactive recalls and reports the provider's estimate. The connection needs the `s3:RestoreObject` permission in addition to read access.

The largest object Koonj can archive is 625 GiB (multipart uploads), subject to the provider's limits.

## Installable storage connectors

Source: https://koonj-docs.appsthatmatter.uk/guides/storage-connectors

On Koonj releases **later than 0.1.1**, each kind of storage is a signed connector bundle (`.connector.zip`) that administrators add, upgrade or remove without reinstalling Koonj. If an administrator doesn't see **Administration → Connectors**, Koonj needs an upgrade.

| Connector | Storage | Use in Koonj |
| --- | --- | --- |
| `local` | Local folders, NAS and NFS | Source. Built in. |
| `smb` | SMB shares mounted on the host | Source |
| `s3` | Amazon S3 and S3-compatible stores | Target |
| `gcs` | Google Cloud Storage | Target |
| `azure-blob` | Azure Blob Storage and ADLS Gen2 | Target |
| `sharepoint` | SharePoint Online and OneDrive for Business | Target |
| `google-drive` | Google Drive folders and shared drives | Target |
| `databricks` | Unity Catalog volumes and DBFS | Target (connections added through the API) |
| `hdfs` | HDFS through WebHDFS, HttpFS or Knox | Target (connections added through the API) |

A new installation includes only `local`, so `s3` must be installed before connecting S3-compatible storage. An upgrade installs `s3` and `smb` automatically if existing connections use them.

## Install a connector

Source: https://koonj-docs.appsthatmatter.uk/guides/storage-connectors

Before starting: installing needs `KOONJ_ADMIN` in a signed-in browser session (API keys are refused). Enabling a connector in a project needs `CONNECTOR_ENABLE`. Connections that store credentials need a wrapping key.

1. **Trust the release key once.** Set `KOONJ_CONNECTOR_TRUSTED_KEYS` to the public release key from https://atmenterprise.github.io/storage-connectors/release-keys.pub, and, if Koonj has internet access, `KOONJ_CONNECTOR_CATALOG_URL` to `https://atmenterprise.github.io/storage-connectors/catalog.json`. The API and every transfer worker need the same values (the CLI applies them).
2. **Install.** Online: **Administration → Connectors → Install**. Offline: download the `.connector.zip` from https://storage-connectors.appsthatmatter.uk (don't unzip it), then **Administration → Connectors → Upload bundle** (up to 256 MB).
3. **Enable** it in each project under **Projects → Storage connectors**.
4. **Add a connection** under **Management → Storage connections → Add connection**, test it, and add it.

If `KOONJ_STORAGE_HOST_ALLOWLIST` is set, add `atmenterprise.github.io`, `github.com` and `*.githubusercontent.com`.

## Upgrade or remove a connector

Source: https://koonj-docs.appsthatmatter.uk/guides/storage-connectors

- **Upgrade:** **Administration → Connectors → Upgrade to**, or upload a newer bundle. New jobs use the newest version; running jobs finish on the version they started with.
- **Pin a version** for a project through the API (`pinnedVersion` on the connector's enabled setting).
- **Remove:** **Remove** next to the version. Koonj refuses to remove a connector's last version while connections use it, or a version a project is pinned to.

## Connector error messages

Source: https://koonj-docs.appsthatmatter.uk/guides/storage-connectors

| Message or symptom | What to do |
| --- | --- |
| `Signed by key …, which is not trusted` | Set `KOONJ_CONNECTOR_TRUSTED_KEYS` to the release key on the API and workers |
| `The host … is not in the allowlist` | Add the host to `KOONJ_STORAGE_HOST_ALLOWLIST` |
| `No connector catalog is configured` | Set `KOONJ_CONNECTOR_CATALOG_URL`, or upload the bundle |
| `The connector catalog returned HTTP 404` | Use the `atmenterprise.github.io` address ending in `catalog.json`. The catalog website isn't the catalog index. |
| **Needs a newer Koonj** | Upgrade Koonj, or install an earlier connector version |
| Storage type shows **Not enabled** | Enable it under **Projects → Storage connectors** |
| **Upload bundle** is missing | The deployment has turned uploads off (`KOONJ_CONNECTOR_ALLOW_UPLOAD=false`) |
| **S3** storage types aren't listed | Install and enable the `s3` connector |
