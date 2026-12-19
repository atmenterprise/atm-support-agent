---
title: Installing Koonj
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/installation/overview
---

# Installing Koonj

## Choose an installation method

Source: https://koonj-docs.appsthatmatter.uk/installation/overview

Every installation runs the same container images.

| | koonj CLI | Docker Compose deployment |
| --- | --- | --- |
| Best for | Evaluation, labs, single-server installs | Cloud hosts and production deployments you manage |
| Prerequisites | Docker | Docker, plus manual configuration |
| Configuration | Generated from a few questions; change with `koonj config set` | Edit `.env` and the realm file yourself |
| Secrets and default passwords | Generated and replaced automatically | You set every `CHANGE_ME` value and change passwords in Keycloak |
| Release verification | Automatic SHA-256 check | `sha256sum -c SHA256SUMS.txt` |
| Upgrades | `koonj upgrade`, with backup and rollback | Manual |

Both produce an ordinary Docker Compose project. A CLI install can later be managed with `docker compose` in `~/.koonj/deployment`.

Koonj can't run without Docker in a supported way.

## Requirements for the koonj CLI

Source: https://koonj-docs.appsthatmatter.uk/installation/overview

| Requirement | Minimum |
| --- | --- |
| Docker | Docker Desktop (macOS, Windows) or Docker Engine (Linux), 24+ with Compose 2.17+ |
| Memory | 4 GB for Docker; 6 GB or more recommended |
| Disk | About 5 GB free |
| Free ports | 80 (console), 8180 (Keycloak), 5432 (PostgreSQL, local only). 5080 with OpenObserve. 443 and 8543 with HTTPS. |
| Platforms | macOS and Linux (x64, arm64) and Windows. Alpine and other musl-based Linux need the npm package. |

On Windows, use Docker Desktop with the WSL 2 backend and **Linux containers**.

## Requirements for Docker Compose

Source: https://koonj-docs.appsthatmatter.uk/installation/overview

| Requirement | Minimum |
| --- | --- |
| Docker | Docker Engine 24+ with Compose v2 (2.17+ for the `smb` profile) |
| Memory | 4 GB, 8 GB recommended |
| Disk | 20 GB for the stack, plus your data |
| Network | In production, HTTPS for the console and Keycloak |

The transparent recall gateway needs a Linux host with `/dev/fuse` and a filesystem such as ext4.

## Install the CLI

Source: https://koonj-docs.appsthatmatter.uk/installation/cli

macOS and Linux:

```bash
curl -fsSL https://github.com/atmenterprise/koonj-cli/releases/latest/download/install.sh | sh
```

The binary goes to `~/.local/bin/koonj`.

Windows (PowerShell):

```powershell
irm https://github.com/atmenterprise/koonj-cli/releases/latest/download/install.ps1 | iex
```

The binary goes to `%LOCALAPPDATA%\Programs\koonj\koonj.exe` and is added to the user `PATH`.

npm (Node.js 22 or later): `npm install -g @appsthatmatter/koonj`, or run once with `npx @appsthatmatter/koonj install`.

The install scripts check the binary against the release's `SHA256SUMS.txt`. The install guide is also at https://www.appsthatmatter.uk/koonj/download/.

## Install Koonj with the CLI

Source: https://koonj-docs.appsthatmatter.uk/installation/cli

1. Run `koonj doctor`. It checks Docker and Compose versions, Docker memory, disk space, free ports and the data folder (on Windows, Linux containers mode; on Linux, FUSE when needed). Fix any failed check first.
2. Run `koonj install` and answer the questions. Defaults: host `localhost`, console port `80`, no HTTPS, data folder `~/.koonj/data`, no OpenObserve, no SMTP, no FUSE/SMB gateway.
3. Save the credentials it shows. The installer replaces the default passwords for the seeded accounts and shows the new ones once. It also saves them to `~/.koonj/initial-credentials.txt`. Move them to a password manager, then delete the file.
4. Run `koonj open` and sign in as `admin@appsthatmatter.uk` with the new password.

Use `localhost` for a laptop install. With a hostname or IP address, other machines can reach the console, but browsers on them can only sign in over HTTPS.

To install without questions: `koonj install --yes --host koonj.lan --ui-port 8080 --data-dir /srv/koonj/data`.

## What the CLI installs

Source: https://koonj-docs.appsthatmatter.uk/installation/cli

| Service | Where |
| --- | --- |
| Console and API | `http://localhost`, or the host and port chosen |
| Keycloak | `http://localhost:8180/admin`, user `admin`. With HTTPS, port `8543`. |
| OpenObserve (optional) | `http://localhost:5080/web` |

Seeded accounts: `admin@`, `operator@` and `viewer@appsthatmatter.uk`, with the `KOONJ_ADMIN`, `KOONJ_OPERATOR` and `KOONJ_VIEWER` roles. To see the Keycloak admin password: `koonj config get KEYCLOAK_ADMIN_PASSWORD --reveal`.

The data folder is mounted into Koonj at `/mnt/koonj`. Register that path as a mounted storage connection to catalog it.

## Install with Docker Compose

Source: https://koonj-docs.appsthatmatter.uk/installation/docker

1. Download `koonj-<version>-koonj-deployment.zip` and `SHA256SUMS.txt` from the same release, verify with `sha256sum --ignore-missing -c SHA256SUMS.txt`, and unzip. Work in the extracted `docker/` directory. (The `koonj-cli-<version>.tar.gz` bundle pulls published images instead.)
2. `cp .env.example .env` and `chmod 600 .env`.
3. Replace every `CHANGE_ME` value with a strong password: `KOONJ_DB_PASSWORD`, `KEYCLOAK_DB_PASSWORD`, `KEYCLOAK_ADMIN_PASSWORD`, `KOONJ_RABBITMQ_PASSWORD`.
4. Set the public URLs **before the first start**: `KOONJ_PUBLIC_UI_URL`, `KOONJ_CORS_ALLOWED_ORIGINS` and `KOONJ_KEYCLOAK_EXTERNAL_URL` (the browser-facing Keycloak URL without the realm path).
5. Set `KOONJ_DATA_MOUNT` to the host folder to catalog. Koonj sees it as `/mnt/koonj`.
6. Choose how Koonj reaches object storage (see the storage file).
7. Start: `docker compose up -d --build --wait`, then check `docker compose ps` and `curl -fsS http://localhost/actuator/health`.

The realm template contains development-only accounts. Replace them or change their passwords in Keycloak before exposing the service.

**Important:** PostgreSQL, Keycloak and RabbitMQ save their passwords in their data volumes on first start. Changing `.env` later doesn't change them and locks Koonj out.

## HTTPS options

Source: https://koonj-docs.appsthatmatter.uk/installation/docker

| Option | When |
| --- | --- |
| HTTPS served by Koonj | Releases later than 0.1.1. Put `tls.crt` and `tls.key` in `certs/`, or with the CLI use `--tls-cert-dir`. HTTP redirects to HTTPS unless both are kept on. |
| HTTPS from your own proxy or load balancer | Set the public URLs to `https://…` and `KOONJ_TRUSTED_PROXIES` to the proxy's address |
| HTTP only | Evaluation on one machine. Browser sign-in over HTTP works on `localhost` only. |

The CLI can set up HTTPS with a certificate you provide (`koonj install --tls-cert-dir <folder>`).

## Running two installs on one machine

Source: https://koonj-docs.appsthatmatter.uk/faq

Set a different `KOONJ_HOME` and `KOONJ_PROJECT_NAME` for each install, and use different ports.

## Release files

Source: https://koonj-docs.appsthatmatter.uk/installation/overview

| File | Contents |
| --- | --- |
| `koonj-<version>-koonj-deployment.zip` | The Docker Compose deployment |
| `koonj-cli-<version>.tar.gz` | The CLI bundle, which runs the published images |
| `manifest.json` | Release information the CLI reads |
| `SHA256SUMS.txt` | Checksums for the files above |

Images are published on Docker Hub under `appsthatmatter/` for `linux/amd64` and `linux/arm64`, so they run on Apple Silicon. Only the Samba image used by the `smb` profile is amd64-only.
