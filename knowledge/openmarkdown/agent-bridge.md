---
title: Connecting an AI agent to OpenMarkdown (agent bridge)
versions: [0.1.0, 0.2.0]
source: https://www.appsthatmatter.uk/openmarkdown/
---

# Connecting an AI agent to OpenMarkdown (agent bridge)

## What the agent bridge does

Source: https://github.com/atmenterprise/openMarkdown

The agent bridge lets Claude Code, Codex CLI, Cursor and other MCP clients work in the open document. An agent can:

- read the open document and the user's selection (which file, which words, which line);
- rewrite the selection as an **undoable** edit;
- scroll to a heading;
- open new documents.

Agent edits stay **unsaved** until the user reviews them, and each can be undone with ⌘Z or Ctrl+Z.

It works through a local MCP server, `@appsthatmatter/openmarkdown-mcp`, which runs on the user's computer. The bridge only accepts connections from that computer.

## Step 1: add the MCP server to the agent

Source: https://www.appsthatmatter.uk/openmarkdown/

The MCP server is published on npm (from 0.2.0), and the agent starts it with `npx` when needed, so Node.js with `npx` must be installed.

Claude Code:

```bash
claude mcp add --transport stdio openmarkdown -- npx -y @appsthatmatter/openmarkdown-mcp
```

Codex CLI:

```bash
codex mcp add openmarkdown -- npx -y @appsthatmatter/openmarkdown-mcp
```

Cursor and other MCP clients: add this to the client's `mcp.json`:

```json
{ "mcpServers": { "openmarkdown": { "command": "npx", "args": ["-y", "@appsthatmatter/openmarkdown-mcp"] } } }
```

## Step 2: turn on the bridge in the editor

Source: https://www.appsthatmatter.uk/openmarkdown/

Either ask the agent to **"open this in openMarkdown"**, and it opens a connected window, or in the editor click **Agent bridge** (in the top bar or footer, or under **Settings & About → Agent bridge** at the bottom of the sidebar) and then **Turn on**.

## Agent bridge troubleshooting

Source: https://www.appsthatmatter.uk/openmarkdown/

| Problem | What to check |
| --- | --- |
| The agent doesn't list OpenMarkdown tools | The MCP server was added with the command above, and the agent was restarted or reloaded afterwards |
| `npx` isn't found | Install Node.js, which includes `npx`, and try again |
| The agent can't see the document | **Agent bridge** is turned on in the editor, and the editor is open in a browser on the same computer as the agent |
| The agent edited the wrong text | Select the intended text first; the agent works on the current selection. Undo with ⌘Z / Ctrl+Z. |
| Agent edits aren't on disk | Agent edits stay unsaved on purpose. Review them, then **Save** (⌘S / Ctrl+S) for a linked file. |
| Remote agent can't connect | The bridge only accepts connections from the same computer, by design |

Report problems with the MCP package at https://github.com/atmenterprise/openMarkdown/issues.
