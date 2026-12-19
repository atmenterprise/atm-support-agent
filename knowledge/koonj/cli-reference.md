---
title: koonj CLI commands
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/cli/commands
---

# koonj CLI commands

## Command summary

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

Run `koonj --help` for every option, or `koonj` alone to list commands and the Koonj releases this CLI supports.

| Command | What it does |
| --- | --- |
| `koonj doctor [--json]` | Check that Docker and the machine are ready. Exits `1` if a check fails. |
| `koonj install` | Download, configure and start Koonj |
| `koonj start`, `stop`, `restart` | Control the stack. `start` waits until every service is healthy. |
| `koonj status [--json]` | Health of each service, and the console, Keycloak and OpenObserve URLs. Exits `3` when Koonj isn't fully running. |
| `koonj logs [service…] [-f] [--tail n]` | Show service logs |
| `koonj open` | Open the console in the browser |
| `koonj mount [--mount-point <path>]` | Mount the catalog on this computer |
| `koonj config get/set/edit` | View or change the configuration |
| `koonj upgrade` | Upgrade to a newer Koonj release |
| `koonj backup`, `koonj restore` | Back up or restore the databases and configuration |
| `koonj uninstall [--purge]` | Remove Koonj from this machine |
| `koonj --version` | Show the CLI version |

## install options

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

| Option | Description |
| --- | --- |
| `--yes`, `-y` | Don't ask questions; use flags and defaults |
| `--config <file>` | Read settings from a JSON file. Flags take precedence. |
| `--host <name>` | Hostname or IP browsers use (default `localhost`) |
| `--ui-port <port>` | Console port (default `80`, or a free alternative) |
| `--tls <mode>` | `http` (default), `both` or `redirect` |
| `--tls-cert-dir <path>` | Folder with `tls.crt` and `tls.key`; turns on `redirect` mode |
| `--https-port <port>` | Console HTTPS port (default `443`) |
| `--data-dir <path>` | Folder to catalog (default `~/.koonj/data`) |
| `--openobserve <email>` | Include OpenObserve, with this admin email |
| `--release <version>` | Koonj release to install (default latest supported) |

If Koonj is already installed, `install` says to use `upgrade` or `config set`. If Docker already holds Koonj data from another install, it stops before changing anything.

## config

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

- `koonj config get [key] [--reveal] [--json]` shows all settings, one setting (such as `ports.ui`) or one `.env` key (such as `KOONJ_LOG_LEVEL`). Secrets are masked unless `--reveal` is passed.
- `koonj config set <key> <value> [--no-apply]` validates a change, updates dependent values and applies it to the running stack. `--no-apply` saves without restarting.
- `koonj config edit` opens `.env` in `$EDITOR`, then validates it.

## logs

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

```bash
koonj logs -f koonj-server
koonj logs --tail 100 koonj-transfer-worker keycloak
```

`-f` keeps streaming; `--tail <n>` limits lines. Common services: `koonj-server`, `koonj-transfer-worker`, `koonj-notification-worker`, `koonj-ui`, `keycloak`, `postgres`, `rabbitmq`, `koonj-fuse`.

## upgrade

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

```bash
koonj upgrade [--release <version>] [--no-backup] [--force] [--allow-downgrade] [--yes]
```

It backs up, merges `.env` with the new release's template, pulls images and restarts. If the new release fails to start, it offers to roll back. `--force` re-applies the current release; `--allow-downgrade` moves to an older one.

## backup and restore

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

- `koonj backup` writes `~/.koonj/backups/koonj-backup-<time>.tar.gz` with the Koonj and Keycloak databases, `.env` and `koonj.json`. The file contains secrets and is readable only by its owner. It doesn't include TLS certificates or keys.
- `koonj restore [file] [--yes]` stops the services that use the database, restores both databases and starts Koonj. Without a file, it lets the user pick a backup.

## uninstall

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

`koonj uninstall` removes the containers and keeps the database volumes and configuration, so a later `koonj install` picks up the same data and secrets. `--purge` also deletes the database and broker volumes, the configuration and secrets, and downloaded releases. The data directory and backups are never deleted.

## Environment variables and exit codes

Source: https://koonj-docs.appsthatmatter.uk/cli/commands

| Variable | Purpose |
| --- | --- |
| `KOONJ_HOME` | Install location (default `~/.koonj`) |
| `KOONJ_PROJECT_NAME` | Compose project name (default `koonj`); lets several installs run side by side |
| `KOONJ_RELEASES_URL` | Use only this release source (an `https://` mirror or `oci://` registry) |
| `KOONJ_DEBUG` | Show stack traces for unexpected errors |
| `NO_COLOR`, `FORCE_COLOR` | Turn colours off or on |

Exit codes: `0` success, `1` failure, `2` unknown command, `3` Koonj isn't fully running (`status`).
