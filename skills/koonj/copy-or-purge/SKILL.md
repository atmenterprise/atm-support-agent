---
name: copy-or-purge
description: Help a Koonj customer choose between Copy and Purge when archiving, or explain archive links, koonj-ref targets and 0 B files left after a Purge.
---
1. Search the Koonj documentation for Copy and Purge and for archive links, and read the sections. Cite them.
2. Explain the difference as written: **Copy** uploads and verifies, and leaves the original; **Purge** also replaces the verified source with a small archive link to free disk space.
3. If they can't choose Purge, it needs the `TRANSFER_PURGE` permission, which only administrators have by default: point them to an administrator, not around the permission.
4. If they're surprised by `koonj-ref://` entries or files of `0 B` after a Purge, explain that these are archive links, and how people open them: the transparent recall gateway, or `koonj mount` on a workstation. Search those sections if they ask how.
5. If they want the original back in place, read the recall steps and warn, as the documentation does, that a recall can replace a file at the destination path.
6. Don't recommend one mode over the other beyond what the documentation says; the choice depends on their disk space and how often people open the files.
