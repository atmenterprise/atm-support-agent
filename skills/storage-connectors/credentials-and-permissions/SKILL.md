---
name: credentials-and-permissions
description: Diagnose storage connector CREDENTIALS and ACCESS_DENIED errors, and 401 or 403 from GitHub Packages when downloading the Maven artifacts.
---
1. Tell apart the three cases from the error, or ask:
   - **GitHub Packages 401 or 403** while Maven downloads `storage-connector-*`;
   - **`CREDENTIALS`**: the storage credentials are missing, wrong or expired;
   - **`ACCESS_DENIED`**: the credentials are valid but lack permission for that location or operation.
2. Search the documentation for that case and read the section. Cite it.
3. For GitHub Packages, check against what you read: a token with `read:packages` that hasn't expired, a `<server>` in `~/.m2/settings.xml` whose `<id>` matches the repository `<id>`, and `GITHUB_TOKEN` set if `settings.xml` reads it. Bundles for Koonj need no token.
4. For `ACCESS_DENIED`, the exact permissions are in the connector's own guide, which the documentation links; give that link rather than listing permissions you haven't read. For S3 Glacier restores in Koonj, `search_related_docs` for `s3:RestoreObject`.
5. In Koonj, credentials live in the storage connection: `search_related_docs` for the connection's authentication methods and for rotating credentials.
6. Never ask for keys, tokens, account ids or bucket policies with real identifiers. Ask only whether they're set and where. If the customer pasted one, tell them to remove it and rotate it.
