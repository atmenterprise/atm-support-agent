---
title: Koonj troubleshooting
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting
---

# Koonj troubleshooting

## First checks

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

Start with the health of the stack:

```bash
koonj doctor && koonj status     # CLI installs
docker compose ps                # Docker Compose deployments
```

Then read the logs of the affected service: `koonj logs <service>` or `docker compose logs <service>`.

## Services won't start or are unhealthy

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

| Symptom | What to check |
| --- | --- |
| A service is unhealthy | Its logs, and that Docker has enough memory (at least 4 GB, 6 GB or more recommended) |
| Services fail after a password was changed in `.env` | PostgreSQL, Keycloak and RabbitMQ keep their original passwords in their volumes. Restore the original values in `.env`. |
| The database refuses connections | PostgreSQL is running, the database URL is right, and the database user has `CONNECT` and `CREATE` privileges |
| The console shows a blank page | Open the browser's developer console. A Keycloak URL mismatch is the most common cause. |
| Compose says `koonj-server` has neither an image nor a build context | Run Compose from the extracted `docker/` directory, listing `docker-compose.yml` first |

## CLI problems

Source: https://koonj-docs.appsthatmatter.uk/cli/troubleshooting

| Problem | What to do |
| --- | --- |
| Docker isn't running, or the user can't use it | Start Docker, or add the user to the `docker` group on Linux |
| A port is already in use | Change the setting the CLI names, for example `koonj config set ports.keycloak 8181` |
| Docker Hub pull rate limit | Sign in with `docker login`, or wait |
| An image or release isn't published | Check the version, or choose another with `--release` |
| A release is newer than this CLI supports | Update the CLI by running the install script again |
| Koonj data from another install exists | `install` stops before changing anything. Keep the data, install alongside with `KOONJ_PROJECT_NAME=koonj2`, or remove it. |
| A certificate is missing, expired or doesn't match its key | Fix the file the CLI names |
| Health check fails: passwords don't match an existing database volume | `.env` was replaced but the volumes remain. Restore the original `.env`, or, only if the data isn't needed, remove the volumes with `koonj uninstall --purge`. |
| Unexpected error | Re-run with `KOONJ_DEBUG=1 koonj <command>` to get a stack trace |

Platform notes:

- **Windows:** Docker Desktop must use WSL 2 and **Linux containers**. FUSE and SMB containers are Linux-only; use `koonj mount` instead.
- **macOS:** a data folder outside the home directory must be added under **Docker Desktop → Settings → Resources → File sharing**. A binary downloaded with a browser is quarantined: run `xattr -d com.apple.quarantine koonj`.
- **Linux:** the user needs access to the Docker socket. Alpine and other musl-based distributions need the npm package.

## Sign-in and access

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

| Symptom | What to check |
| --- | --- |
| Sign-in loops, or the API returns `401` | The configured external Keycloak URL must match what the browser sees. Check the console client's redirect URIs, that the API can reach Keycloak, and that server clocks agree. |
| Keycloak rejects the redirect URI | The realm was first imported with a different public console URL. Update the `koonj-ui` client's redirect URIs in Keycloak. |
| "Signing in needs a secure connection" | Browser sign-in over HTTP works on `localhost` only. Use the HTTPS URL, or set up HTTPS. |
| **Workspace access pending** | Assign a Koonj role in Keycloak, then sign out and back in |
| API returns `403` | The user's roles, effective permissions in **Administration → Permissions**, project membership and job ownership |
| API returns `404` for something that exists | It belongs to another project. Check the `X-Koonj-Project` header. |
| Lost the passwords the CLI generated | They're in `~/.koonj/initial-credentials.txt` until deleted. Otherwise run `koonj config get KEYCLOAK_ADMIN_PASSWORD --reveal`, sign in to the Keycloak admin console and reset the account's password. |

## Storage and transfers

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

| Symptom | What to check |
| --- | --- |
| A scan can't see files | Use a path visible inside the containers, such as `/mnt/koonj/...`. Check filesystem permissions and the connection test. |
| **Save connection** stays disabled | Run **Test Connection** first; a successful test enables saving |
| Encrypted access keys can't be saved | No wrapping key is configured. Set `KOONJ_STORAGE_KEY_PROVIDER` and its keys on the API and workers. |
| A custom S3 endpoint is rejected | Use HTTPS, or for isolated testing allow HTTP with `KOONJ_STORAGE_ALLOW_INSECURE_ENDPOINTS=true` |
| `unable to find valid certification path` | The endpoint uses a private CA. Add the CA to Koonj. |
| A job is rejected with `409` | Another job holds overlapping paths. Wait for it to finish or pause. |
| Large archives fail with `Could not communicate with the S3 endpoint` | If the logs show `Acquire operation took longer than ...`, raise `KOONJ_S3_CONNECTION_ACQUIRE_TIMEOUT`, or lower `KOONJ_S3_MAX_CONNECTIONS` for slow endpoints |
| A recall is waiting | A cold S3 object needs a provider restore. The job or gateway logs show the estimate. |
| Jobs queue while workers are idle | The worker pool routing and endpoint limits. Escalate if unclear. |
| A connector won't install, or its storage type is missing | See the connector error messages in the storage file |

## A job is stuck after a worker crash

Source: https://koonj-docs.appsthatmatter.uk/faq

If a transfer worker crashes mid-transfer, the job keeps its path reservations, because the worker might still be writing. Koonj doesn't take the job over automatically. An operator must confirm the worker is gone, reconcile storage, and release the job. This needs database access and care: **escalate to level 3 / engineering** rather than guiding a customer through it.

## Notifications

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

| Symptom | What to check |
| --- | --- |
| A notification is missing | Run the channel test, then check rule filters, delivery history and the notification worker's logs |
| Job email isn't sent | The user needs a verified sign-in address and email turned on in **Settings → Email notifications**. Jobs created before then have no recipient. |
| Duplicate email | A retry after an interrupted SMTP exchange can resend a message the relay already accepted |
| Invitations have the wrong link | Set the public console URL (`KOONJ_PUBLIC_UI_URL`) on the notification worker |

## Observability

Source: https://koonj-docs.appsthatmatter.uk/operations/troubleshooting

| Symptom | What to check |
| --- | --- |
| OpenObserve returns HTTP `401` | `OPENOBSERVE_AUTHORIZATION` must be `Basic ` followed by Base64 of `email:password` |
| No metrics | Allow a minute for the first export, and run a scan or transfer |
| Dashboards are missing | Set `KOONJ_OPENOBSERVE_DASHBOARDS_AUTHORIZATION` to a credential that can create dashboards |

## What to collect before escalating

Source: https://koonj-docs.appsthatmatter.uk/support

- What the customer did, expected and saw.
- The Koonj release and CLI version (`koonj --version`).
- Operating system, Docker and Compose versions, and storage provider.
- `koonj doctor --json` and `koonj status --json`, or `docker compose ps`.
- The relevant log lines from `koonj logs <service>` or `docker compose logs <service>`.

Ask the customer to remove passwords, tokens, access keys and internal hostnames before sharing anything. The CLI redacts secrets it knows about; logs from other tools may not.

## Where issues are reported

Source: https://koonj-docs.appsthatmatter.uk/support

| Project | Where |
| --- | --- |
| Koonj platform (API, console, workers, gateway, deployment) | Contact Apps That Matter (support ticket) |
| koonj CLI | https://github.com/atmenterprise/koonj-cli/issues |
| Koonj documentation | https://github.com/atmenterprise/koonj-docs/issues |

**Security vulnerabilities must never be reported in a public issue.** Report them privately to Apps That Matter with steps to reproduce and affected versions.
