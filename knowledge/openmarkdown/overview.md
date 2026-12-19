---
title: OpenMarkdown overview
versions: [0.1.0, 0.2.0]
source: https://www.appsthatmatter.uk/openmarkdown/
---

# OpenMarkdown overview

## What OpenMarkdown is

Source: https://www.appsthatmatter.uk/openmarkdown/

OpenMarkdown (also written openMarkdown) is a calm, private Markdown editor and viewer for words, data and AI agents, made by Apps That Matter. It runs entirely in the browser at https://openmarkdown.appsthatmatter.uk/. People write with a live preview, open many documents at once, keep files on disk in sync, share a read-only copy as a link, and export to Markdown, text, PDF, Word or HTML.

There is **no account and no server**: documents stay on the user's device.

It's free and open source under the Apache License 2.0.

## Main features

Source: https://github.com/atmenterprise/openMarkdown

- A workspace with a collapsible, resizable sidebar for documents and open folders, and a top bar for layout, Share, Export and display settings. On phones the sidebar opens as a drawer.
- Several documents at once: create, upload or drop as many as needed.
- Open whole folders as trees.
- Live GitHub Flavored Markdown preview: tables, task lists, blockquotes and code blocks.
- Three layouts: **Editor**, **Split** and **Preview**, plus **Full screen**.
- A formatting toolbar with keyboard shortcuts.
- Light, Dark and Sepia themes, and text sizes from 11 px to 24 px.
- Read-only **share links**.
- **Export** to Markdown, plain text, PDF, Word (`.docx`) or HTML.
- **Live file sync** with files on disk (Chrome and Edge).
- An **agent bridge (MCP)** so Claude Code, Codex CLI, Cursor and other MCP clients can work in the open document.
- Installable as a desktop app (PWA) that opens Markdown files from the file manager.

## Privacy and where documents are kept

Source: https://github.com/atmenterprise/openMarkdown

- Everything runs in the browser. Drafts and files are processed locally and never sent to Apps That Matter's servers.
- Documents, the open document, layout, theme, text size and sidebar state are kept in the browser's **local storage**, so they're there on the next visit in the same browser.
- Share links carry the document compressed in the link's fragment (the part after `#`), which browsers never send to a server.
- The agent bridge only accepts connections from the user's own computer.
- Subscribing to product updates (from **Settings & About → Subscribe for updates**) sends only the email and details typed into the form, never documents.

## High-level architecture

Source: https://github.com/atmenterprise/openMarkdown

OpenMarkdown is a static web app that runs only in the browser. Documents never leave the browser: they're stored in local storage, shared through compressed link fragments, and exported in the browser. The optional agent bridge is a small local MCP server (`@appsthatmatter/openmarkdown-mcp`) that runs on the user's computer and talks to the open editor.

## Releases

Source: https://www.appsthatmatter.uk/releases/

| Version | Date | Highlights |
| --- | --- | --- |
| 0.2.0 | 2026-12-07 | The agent bridge's MCP server is published to npm as `@appsthatmatter/openmarkdown-mcp`, so connecting an agent takes one command |
| 0.1.0 | 2026-11-28 | First release: editor with live preview, live file sync, agent bridge, five export formats, share links, themes |

The web editor always serves the latest version. The version number mostly matters for the MCP package.
