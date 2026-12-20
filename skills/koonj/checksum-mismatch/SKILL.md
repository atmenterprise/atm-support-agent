---
name: checksum-mismatch
description: Diagnose a Koonj transfer that isn't marked Verified, ends in PARTIAL_FAILURE or FAILED, or a file the customer thinks arrived corrupt.
---
1. Search the Koonj documentation for lineage and checksums, and read the section, so you explain verification in its terms: SHA-256 on both sides, recorded in the file's lineage, **Verified** only when they match. Cite it.
2. Find out from the conversation, or ask:
   - archive or recall, Copy or Purge, and the job's state (`PARTIAL_FAILURE`, `FAILED`, still running);
   - whether the file changed on the source while the job ran;
   - the storage provider, and the error on the failed files in **Activity log**.
3. Reassure from what you read: Purge only replaces a source file after a verified archive, so an unverified file still has its original.
4. Search for the specific error. Common documented causes: `Could not communicate with the S3 endpoint` on large archives (connection settings), a cold storage class that needs a provider restore before a recall, and `unable to find valid certification path` (a private CA).
5. If the documentation has a fix, answer with it and cite it. If the checksums differ with no documented cause, don't guess: complete the draft (job ID, file path pattern, provider, release, the lineage's two checksums without the file contents) and offer to create the ticket.
