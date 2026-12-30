# MySQL Query Assistant

An open-source DBeaver assistant that turns plain-language goals into reviewable MySQL SQL drafts.

The planned first version sends a user's goal and relevant schema to a backend LLM API, then returns a query draft with assumptions and an explanation. It must not execute SQL or require database credentials.

SQL-generation guidance and test examples will be versioned in the repository. Treat schemas and prompts as user data; do not log sensitive contents by default.