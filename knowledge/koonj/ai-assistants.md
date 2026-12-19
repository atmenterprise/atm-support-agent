---
title: Using Koonj with AI assistants (MCP)
versions: [0.1.0, 0.1.1]
source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants
---

# Using Koonj with AI assistants (MCP)

## What the MCP server does

Source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants

Koonj has a built-in Model Context Protocol (MCP) server. Claude Desktop, Cursor, Windsurf and other MCP-capable assistants can find files, explain where they're stored, show their history, and start archives or recalls in plain language.

| People ask | The assistant uses |
| --- | --- |
| "Which storage locations are in this project?" | `list_storage_locations` |
| "Find cold files under `projects/2023/`." | `search_catalog_files` |
| "What's the checksum and archive state of this file?" | `get_file_details` |
| "Show the transfer history for `docs/report.pdf`." | `get_file_lineage` |
| "How much space is free on each location?" | `get_storage_status` |
| "Archive this folder with Copy." | `queue_archive` |
| "Restore this file." | `queue_recall` or `sync_recall_file` |
| "Is my job finished?" / "Pause that job." | `get_job_status`, `control_job` |
| "Rescan the media share." | `trigger_catalog_scan` |
| "Is Koonj healthy?" | `get_system_health` |

## Permissions and data

Source: https://koonj-docs.appsthatmatter.uk/faq

- The assistant uses the user's personal access token, so it has **exactly the user's permissions, in one project**. A Viewer's assistant can search and read but not start transfers. It can't purge unless the user can, and it only sees the user's own jobs.
- Koonj doesn't call any AI service itself. When an assistant is connected, the results of the tools it calls (file names, paths, metadata) go to that assistant and its model provider. Choose an assistant that meets your data policies.
- Ask the assistant to describe what it's about to do before queuing an archive or recall, especially with Purge or when a recall could replace files. Keep tool approval on in the assistant for tools that change data.

## Connect an assistant

Source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants

1. Switch to the project the assistant should work in. Each token is tied to one project.
2. **Integration → MCP & AI Assistant → Generate token.** Name it after the assistant, choose an expiry, and copy it: Koonj shows it only once.
3. Click **Test connection** to check the token and see which tools it can use.
4. Copy the example under **Client configuration** for the assistant.

Any MCP client that supports HTTP with Server-Sent Events can connect to `<console URL>/api/v1/mcp/sse` with the header `Authorization: Bearer <token>`. For a local CLI install the URL is `http://localhost/api/v1/mcp/sse`.

## Claude Desktop

Source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants

Claude Desktop connects through a small bridge script that ships with Koonj (`mcp-bridge.mjs`) and needs Node.js 20 or later.

1. Find `mcp-bridge.mjs`: on a CLI install at `~/.koonj/deployment/mcp/mcp-bridge.mjs`; on Docker, in the deployment's `mcp/` folder. Ask the administrator if you can't reach the server.
2. Open Claude Desktop's config: `~/Library/Application Support/Claude/claude_desktop_config.json` (macOS) or `%APPDATA%\Claude\claude_desktop_config.json` (Windows).
3. Add a `koonj` entry under `mcpServers` with `command` set to the absolute path of `node`, `args` set to the bridge path plus `--url <console URL>/api/v1/mcp/sse` and `--project <project ID>`, and `env` containing `KOONJ_TOKEN`.
4. Quit and reopen Claude Desktop.

## Keep tokens safe

Source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants

- Treat the token like a password. Never put it in shared files or source control.
- Set an expiry, and use one token per assistant or computer.
- Revoke a token under **Personal Access Tokens** when it's no longer used or might be exposed. Revocation is immediate; open connections close within about 20 seconds.
- After an administrator changes a user's roles, revoke and recreate the tokens.
- Jobs an assistant queued keep running after its token is revoked. Pause or stop them in **Activity log** if needed.

## MCP troubleshooting

Source: https://koonj-docs.appsthatmatter.uk/guides/ai-assistants

| Problem | What to check |
| --- | --- |
| The assistant shows no Koonj tools | Restart the assistant after editing its config; check file paths and JSON syntax |
| **Test connection** fails | The token may be expired or revoked. Create a new one. |
| A tool returns a permission error | The user's role lacks that permission. Ask an administrator. |
| The assistant sees the wrong files | The token belongs to another project. Create one in the right project. |
| Connections drop behind a company proxy | The administrator must allow the MCP routes through the reverse proxy and route them to a single Koonj instance |
