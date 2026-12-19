---
title: OpenMarkdown troubleshooting and FAQ
versions: [0.1.0, 0.2.0]
source: https://github.com/atmenterprise/openMarkdown
---

# OpenMarkdown troubleshooting and FAQ

## Is OpenMarkdown free? Do I need an account?

Source: https://github.com/atmenterprise/openMarkdown

It's free and open source (Apache License 2.0). There's no account and no sign-in.

## Where are my documents stored?

Source: https://github.com/atmenterprise/openMarkdown

In the browser's local storage, on the user's device. They aren't uploaded anywhere. As a result:

- documents are only in the browser and device where they were written;
- clearing the browser's site data for OpenMarkdown removes them;
- Apps That Matter can't recover lost documents, because it never has a copy.

Recommend exporting important documents (Export → Markdown) or working on files opened from disk.

## A file won't open

Source: https://github.com/atmenterprise/openMarkdown

| Cause | What to do |
| --- | --- |
| The file is larger than 2 MB | Only files up to 2 MB can be opened by drop or upload |
| Unsupported type | Drop `.md`, `.markdown` or `.txt`. In open folders, only `.md` and `.markdown` open; other files are greyed out. |
| Safari doesn't offer **Open with → OpenMarkdown** | File handling needs Chrome or Edge with the installed app. In Safari, drag and drop or use **Upload files**. |
| The browser asks for file access | Approve the prompt so OpenMarkdown can read the file |

## Changes on disk don't appear, or Save is missing

Source: https://github.com/atmenterprise/openMarkdown

Live file sync and saving back to disk work only in **Chrome and Edge**, for files opened from the computer or from an open folder. In other browsers files open as copies: export to save changes. In Chrome and Edge, changes on disk appear within half a second; if there were unsaved edits, a banner asks whether to reload or keep them.

## My open folders disappeared after reloading

Source: https://github.com/atmenterprise/openMarkdown

Expected: open folders aren't remembered between visits. Open them again. Documents themselves are kept.

## Who can see a share link?

Source: https://github.com/atmenterprise/openMarkdown

Anyone who has the link. The document is inside the link (after `#`), which browsers never send to a server, so Apps That Matter never receives it. The link is a read-only snapshot; to share later edits, create a new link.

## Can my AI agent edit my document?

Source: https://www.appsthatmatter.uk/openmarkdown/

Yes, with the agent bridge: add `@appsthatmatter/openmarkdown-mcp` to the agent and turn on **Agent bridge** in the editor. Edits are undoable and stay unsaved until reviewed. See the agent bridge file for setup.

## Installing the desktop app

Source: https://github.com/atmenterprise/openMarkdown

Use **Settings & About → Install app** in Chrome or Edge on a desktop computer. **Settings & About → Desktop setup** has steps per platform.

## Reporting a problem

Source: https://github.com/atmenterprise/openMarkdown

Collect the browser and version, operating system, what was done and what happened, and, for agent bridge problems, the agent (Claude Code, Codex CLI, Cursor…) and the OpenMarkdown MCP package version. Ask the customer not to paste private document content. Issues go to https://github.com/atmenterprise/openMarkdown/issues.
