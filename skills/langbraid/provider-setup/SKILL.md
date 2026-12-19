---
name: provider-setup
description: Diagnose a LangBraid model provider that fails to connect, authenticate or build, such as missing credentials, a model without tool support or a wrong module.
---
1. Find out which provider and model the customer uses, and the exact error. Ask if the conversation doesn't say.
2. Search the LangBraid documentation for the provider's module, class and credentials, and read the section. Check, from what you read:
   - the provider's module is on the classpath, at the same version as the other LangBraid modules (the BOM);
   - the credentials the section names are set in the environment of the process that runs the agent;
   - the model supports tools, if the agent has tools or a typed answer.
3. If the error says the request was rejected or is not retryable, search the documentation for what non-retryable errors mean.
4. Answer with the documented fix and cite it. Tell the customer never to paste their key; ask only whether it is set.
5. If the provider or model isn't in the documentation, use kind `NOT_COVERED`.
