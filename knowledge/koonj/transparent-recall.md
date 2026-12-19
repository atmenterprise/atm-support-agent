---
title: Transparent recall and koonj mount
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway
---

# Transparent recall and koonj mount

## What transparent recall does

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

After an archive with **Purge**, each source file becomes an archive link. The recall gateway shows those links as the original files. When someone reads a file's contents, the gateway asks Koonj to recall it and then serves the restored file. People never see a Keycloak prompt.

There are two ways to use it:

- **Server-side gateway (Linux host):** a FUSE gateway container, optionally shared over SMB so Windows, macOS and Linux clients can connect without installing anything.
- **`koonj mount` on a workstation:** mounts the catalog as a drive or folder on Windows, macOS or Linux.

## Server-side gateway requirements

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

- A Linux Docker Engine host with `/dev/fuse`.
- A backing filesystem that stores short symbolic links inline, such as ext4.
- With the CLI on Linux: answer yes to the FUSE and SMB questions during `koonj install`, or run `koonj config set fuse.enabled true` and `koonj config set fuse.smb true`.
- With Docker Compose: run the host setup script from the release, point Koonj and the gateway at the same backing folder, give the gateway's service account its credentials in Keycloak, and start the `fuse` (and optionally `smb`) profile. Full steps are in the recall gateway guide.

The gateway uses **Default project** unless it's configured for a specific project.

## Connect to the SMB share

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

The share is named `Koonj`, is **read-only**, and uses the SMB account `koonj` with the password the administrator set.

- **Windows:** in File Explorer enter `\\gateway-host\Koonj`. To map a drive: **This PC → Map network drive**, choose a letter such as `K:`, and tick **Reconnect at sign-in**.
- **macOS:** Finder → **Go → Connect to Server** (⌘K), enter `smb://gateway-host/Koonj`, choose **Registered User**.
- **Linux:** on the gateway host, browse the share folder directly; from another host, open `smb://gateway-host/Koonj` in the file manager.

Save edited copies somewhere writable, because the share is read-only.

## Avoid accidental recalls

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

Reading a file's contents triggers a recall. Previews and thumbnails read contents.

- **Windows:** close the **Preview pane**. The share marks files offline so Explorer avoids building thumbnails.
- **macOS:** use **List** view, hide the Preview pane, turn off **Show icon preview** and keep Quick Look closed.
- Turn off indexing for the share.

Opening a file's properties doesn't trigger a recall; only reading its contents does.

## Cold storage through the gateway

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

If the object is in Glacier Flexible Retrieval or Deep Archive, Koonj starts a provider restore and the file manager shows a temporary "can't open" error. Try again when the restore is ready. Administrators can see the estimate in the gateway's logs. The archive connection needs `s3:RestoreObject`.

## Gateway troubleshooting

Source: https://koonj-docs.appsthatmatter.uk/installation/recall-gateway

| Symptom | What to check |
| --- | --- |
| Files recall while browsing | Turn off thumbnails, previews and indexing for the share |
| Can't reach the share | From Windows, `Test-NetConnection gateway-host -Port 445`. Check the share's bind address and the firewall. |
| Credentials rejected | Use the `koonj` SMB account. Disconnect existing mappings before reconnecting with new credentials. |
| File fails to open temporarily | A cold object may still be restoring. Check the gateway logs (`docker compose logs koonj-fuse`). |
| Windows still shows the Offline attribute after a recall | Expected. Check the catalog for the current storage state. |
| Old-style archive links | Recall them through the catalog and purge them again |

## koonj mount on a workstation

Source: https://koonj-docs.appsthatmatter.uk/cli/mount

`koonj mount` mounts the catalog on the computer where Koonj is installed with the CLI. Archived files appear at their original size and are recalled when opened. Koonj must be installed and running. Leave the command running; press **Ctrl-C** to unmount.

| Platform | Needs | Default mount point |
| --- | --- | --- |
| Windows | Java 21+, and WinFsp | Drive `K:` |
| macOS | Java 21+, and macFUSE (allow its system extension) | `~/Koonj` |
| Linux | Java 21+, and `fuse3` with `/dev/fuse` | `~/Koonj` |

Choose another place with `--mount-point`, for example `koonj mount --mount-point ~/Archive` or `--mount-point L:\`. On Windows the drive letter must be free; on macOS and Linux the folder must be empty.

When Koonj serves HTTPS with a certificate from a private CA, Java on the computer must trust that CA (import it with `keytool -importcert -cacerts`). Public CA certificates work without setup.

## koonj mount errors

Source: https://koonj-docs.appsthatmatter.uk/cli/mount

| Message | What to do |
| --- | --- |
| Java is not installed or not on PATH / Java is too old | Install Java 21 or later, for example Eclipse Temurin |
| WinFsp is not installed | Install it from winfsp.dev, then run `koonj mount` again |
| macFUSE is not installed | Install macFUSE and allow its system extension |
| `/dev/fuse` is missing | Install `fuse3` and run `sudo modprobe fuse` |
| `unable to find valid certification path` | Java doesn't trust the certificate. Import the CA. |
| The drive is already in use | Choose a free letter with `--mount-point` |
| The folder isn't empty | Choose an empty folder with `--mount-point` |

Opening a file in a cold storage class returns an error until the provider restore completes.
