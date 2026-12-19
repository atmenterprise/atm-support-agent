---
title: Using the Koonj console
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/guides/user
---

# Using the Koonj console

## Sign in and choose a project

Source: https://koonj-docs.appsthatmatter.uk/guides/user

Use **Sign In**, or **Continue with Google** or **Continue with GitHub** if enabled. If registration is on, **Create Account** is available. Accounts without a Koonj role see **Workspace access pending** until an administrator assigns one. After a role change, sign out and back in.

Switch projects with the project selector in the top bar. Press **⌘K** or **Ctrl+K** to search files, metadata and pages.

| Page | What it's for |
| --- | --- |
| **Home** | Overview, recent jobs, active transfers, **Quick access** to starred files |
| **Catalog** | Browse, inspect and move files |
| **Activity log** | Jobs you started in this project |
| **Storage status** | Connectivity, usage and capacity per location |
| **Management** | Storage connections, scans, file temperature policies |
| **Projects** | Members and email invitations |
| **Integration** | Notifications, alerts, API and MCP access |
| **Administration** | Permissions, connectors, telemetry and observability |

Which pages appear depends on the user's permissions.

## Browse the catalog

Source: https://koonj-docs.appsthatmatter.uk/guides/user

1. Open **Catalog** and pick a location under **Storage locations**.
2. Browse the folder tree or breadcrumbs. The header shows total size, file count and folder count.
3. Click **Scan** to refresh a location (if permitted) and follow progress in **Activity log**.
4. Sort by Name, Size, Storage state, Temperature, Modified, Integrity or Tags.
5. Star a file or folder to add it to **Quick access** on Home.

Check the selected scope before a bulk action: a catalog-wide selection can include items on other pages and in subfolders.

## Inspect a file

Source: https://koonj-docs.appsthatmatter.uk/guides/user

Open a file, or use its info icon, to open the **Metadata inspector**:

- **Metadata:** storage state, attributes and checksum.
- **Lineage:** every transfer, newest first, with source, destination, job ID and both SHA-256 checksums. **Verified** means they match.
- **Properties:** tags and name-value pairs. Edit, then **Save metadata**.

Select several items and click **Edit metadata** to edit them together. A folder's checksum report can be downloaded as CSV from lineage.

## Archive to S3

Source: https://koonj-docs.appsthatmatter.uk/guides/user

1. In a mounted location, select files or folders and click **Archive to S3**.
2. Choose the **Destination** bucket.
3. Choose the **Archive mode**: **Copy** keeps the originals; **Purge** frees source disk space and leaves archive links (needs purge permission).
4. Choose a **Storage class**, such as `STANDARD`.
5. Click **Submit archive**, then check the per-file results of the job in **Activity log**.

With Purge, people can still open the files from a file manager through the transparent recall gateway.

## Recall to mounted storage

Source: https://koonj-docs.appsthatmatter.uk/guides/user

1. Select an archived file or folder and click **Recall to Source**.
2. If asked, choose the **Archive source**. Each recall job uses one archive source.
3. Choose the **Destination** and check the path. **A recall can replace a file at that path.**
4. Leave **Remove the S3 copy after restoring** unchecked to keep the archived object.
5. Click **Submit recall** and check the result.

Objects in Glacier Flexible Retrieval or Deep Archive must be restored by the provider first. Wait, then retry.

## Track and control jobs

Source: https://koonj-docs.appsthatmatter.uk/guides/user

Open a row in **Activity log** for progress, events and per-file outcomes. Use **Pause**, **Resume**, **Stop** and **Restart** where allowed. Pause and stop take effect at the next safe checkpoint, after active files finish.

| Problem | What to do |
| --- | --- |
| Job failed or partially failed | Open the per-file results and fix the cause before retrying |
| Submission rejected because paths are in use | Another job holds overlapping paths. Wait for it to finish or pause. |
| Recall of a cold object failed | Wait for the provider restore, then retry |

## Storage status and email settings

Source: https://koonj-docs.appsthatmatter.uk/guides/user

- **Storage status** shows connectivity, cataloged usage and capacity for each location in the project.
- **Profile menu → Settings → Email notifications** turns job email on or off, mutes categories or snoozes delivery. Job email goes to the user's verified sign-in address.

## Administration: projects and members

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

Open **Projects** to create, rename or delete a project and manage members. To invite someone:

1. Under **Email invitations**, pick an enabled email channel, or click **Configure email channel**.
2. Enter the address and click **Invite by email**.
3. Track it under **Pending invitations**. The recipient accepts with a verified account.

Invitation links use the configured public console URL (`KOONJ_PUBLIC_UI_URL`).

## Administration: roles and permissions

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

Assign roles in Keycloak under **Users → Role mapping**. In Koonj, **Administration → Permissions** changes the Operator and Viewer grants. Administrator permissions are fixed. After changing a user's roles, they should revoke and reissue any MCP tokens.

By default every new self-registered account joins the **Koonj Administrators** group and becomes administrator of its own private project. Change the default group, or turn off self-registration in Keycloak, if that doesn't suit the deployment.

## Administration: scans and temperature

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

- **Scan Now** in **Management** queues scans for every eligible source connection. **Scan** in **Catalog** scans one location. Scans appear in **Activity log**.
- **Management → Rules & policies → File temperature** sets the project's `HOT`, `WARM` and `COLD` thresholds by last-modified time. Temperature classifies; it doesn't move files.

## Administration: notifications and alerts

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

Open **Integration → Notifications & Alerts**:

1. Create a channel: SMTP, generic webhook, Slack or Microsoft Teams. Click **Test** to send a test message.
2. Attach channels to enabled rules.
3. Check delivery history for outcomes and retries.

| Rule | Use |
| --- | --- |
| Batch completion | Report large completed jobs |
| Transfer failure | Alert on failed jobs or failed files |
| Quota | Warn as files, connections or concurrency approach limits |
| License | Warn before a configured license expires |

## Administration: monitoring

Source: https://koonj-docs.appsthatmatter.uk/guides/administration

Users with the `OBSERVABILITY_VIEW` permission can open **Administration → Observability** for server health and the OpenObserve dashboards (when OpenObserve is installed).
