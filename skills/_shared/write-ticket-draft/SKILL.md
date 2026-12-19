---
name: write-ticket-draft
description: Complete the ticket draft and offer to create the ticket, when the customer is still stuck after two attempts or asks for a ticket or a person.
---
1. Set `summary` to one line that names the product, the failing action and the symptom, for example "Archive to S3 fails at part 14 with a checksum mismatch". At most 160 characters.
2. Write `description` in Markdown with these parts, each only if known:
   - **What happens:** the symptom and the exact error message.
   - **Expected:** what the customer expected instead.
   - **Environment:** product version, Java or OS version, provider or storage.
   - **Steps to reproduce:** numbered, from the conversation.
   - **Already tried:** what the customer tried and what you suggested, with the documentation sections you cited.
   Never include passwords, tokens or keys; write "[removed]" in their place.
3. Set `type`: `problem` for something broken, `incident` if it affects a running production system now, `question` for how-to, `feature_request` for something the product doesn't do. Set `severity` from the impact the customer described: `critical` only for production down or data loss.
4. Set `githubLinks` only to GitHub issue or pull request links the customer gave.
5. In the reply, say briefly that the team will take it from here, and that the customer can check the draft before creating the ticket. Don't promise a reply time or a fix.
6. Add a quick reply labelled "Create the ticket" with action `create`.
7. Use kind `QUESTION` if the reply makes no claims about the product; otherwise cite your sources as usual.
