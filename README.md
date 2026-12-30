# MySQL Query Assistant

A small, local backend that turns a natural-language goal and a supplied schema into a reviewable MySQL query draft. It does not connect to a database, request database credentials, or execute SQL.

## Requirements

- Python 3.10+
- An API key for an OpenAI-compatible chat-completions provider

The application has no third-party Python dependencies. The backend loads its generation rules from [`skills/sql-generation/SKILL.md`](skills/sql-generation/SKILL.md) at runtime and sends those rules to the configured LLM provider with each request.

## Run locally

```powershell
py -3 -m venv .venv
.\.venv\Scripts\Activate.ps1
Copy-Item .env.example .env
```

Set `OPENAI_API_KEY` in `.env`, then start the API:

```powershell
$env:PYTHONPATH = "src"
python -m mysql_query_assistant.server
```

The server binds to `127.0.0.1:8000` by default. `OPENAI_BASE_URL`, `LLM_MODEL`, and `PORT` can be set in `.env` to use another compatible endpoint, model, or local port.

## Generate a draft

Send a goal and the relevant schema to `POST /api/generate`:

```powershell
$body = @{
  goal = "Show the five most recent orders"
  schema = @{
    tables = @(
      @{
        name = "orders"
        columns = @("id", "created_at", "total")
      }
    )
  }
} | ConvertTo-Json -Depth 6

Invoke-RestMethod -Method Post `
  -Uri http://127.0.0.1:8000/api/generate `
  -ContentType "application/json" `
  -Body $body
```

The response is either a `draft` containing `sql`, `explanation`, and `assumptions`, or a `clarification` with no SQL. The API checks explicit requested identifiers and generated SQL references against the supplied schema, and accepts only a single read-only `SELECT`/`WITH ... SELECT` statement. It does not provide an execution endpoint.

## DBeaver workflow

There is no DBeaver plugin or extension in this starter. For now, keep DBeaver and the assistant separate: copy the relevant table/column names from DBeaver, submit them with the goal to the local API (for example with the PowerShell request above or a REST client), inspect the returned draft, then manually copy it into DBeaver's SQL editor for review. The assistant never receives database passwords or connects to DBeaver.

## Tests

Run the focused tests from the repository root:

```powershell
$env:PYTHONPATH = "src"
python -m unittest discover -s tests -v
```

Tests use a stub LLM client and do not call an external provider.

## Privacy and safety

- Provider credentials stay in the backend process; `.env` is ignored by Git.
- The goal and supplied schema are sent to the configured LLM provider. Choose a provider appropriate for that data.
- The API does not log request bodies, goals, schema, or generation prompts.
- The local server binds only to loopback by default.
- Generated SQL is a draft for human review only. The backend has no database driver and never executes it.