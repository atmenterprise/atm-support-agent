---
name: connect-an-agent
description: Set up or troubleshoot OpenMarkdown's agent bridge, so Claude Code, Codex CLI, Cursor or another MCP client can work in the open document.
---
1. Find out which agent they use and what fails: the agent shows no OpenMarkdown tools, `npx` isn't found, the agent can't see the document, edits went to the wrong text, edits aren't on disk, or a remote agent can't connect.
2. Search the documentation for the agent bridge steps and troubleshooting, and read them. Cite them.
3. Walk the two steps in order, as written: add the MCP server to the agent with the documented command for their agent (then restart or reload the agent), and turn on **Agent bridge** in the editor.
4. Check the documented limits before suggesting anything else: Node.js with `npx` installed; the editor open in a browser on the **same computer** as the agent (remote connections are refused by design); agent edits stay unsaved until reviewed and saved.
5. The npm package needs OpenMarkdown 0.2.0 or later. If they're on 0.1.0 or don't know, say what the release notes say.
6. If none of that fixes it, complete the draft with the agent, the MCP package version, the browser and the operating system, without document content, and offer the ticket or the GitHub issues link the documentation gives.
