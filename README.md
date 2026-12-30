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

## DBeaver Community extension

The repository includes a DBeaver Community plug-in in `dbeaver-plugin`. It contributes a **MySQL Query Assistant** view with fields for the local API endpoint, goal, optional context, and schema JSON. The schema can be entered manually or filled from the current selection in DBeaver's Database Navigator.

To import metadata, select one or more **table nodes** in Database Navigator, then click **Import selected tables** in the assistant view. The selected tables must belong to one schema/catalog; schema nodes are not expanded. DBeaver reads only those tables' names and column names through its entity metadata API. This does not read rows, types, descriptions, constraints, indexes, or other objects. Import is capped at 25 tables and names must match the backend's simple-identifier format. If the selection is unsupported, the schema field is left unchanged.

The generated schema JSON uses the backend contract:

```json
{"tables":[{"name":"orders","columns":["id","created_at","total"]}]}
```

**Exactly what leaves DBeaver:** on Generate, the extension sends one HTTP `POST` to the configured loopback `/api/generate` endpoint with only `goal` and `schema` JSON properties. `goal` contains the entered goal and optional context; `schema` contains only the manually entered JSON or the selected table names and column names. The selected schema/catalog identity is used locally to reject mixed selections and is not included in the payload. No connection credentials, connection settings, row data, or SQL history are sent. The local backend then forwards the goal and schema to its configured LLM provider, as described in Privacy and safety. The extension displays drafts or clarification responses and offers a copy action for drafts; it has no SQL execution action.

### Build and install

Build requirements: JDK 25 and Maven 3.9+. The Tycho target is pinned to DBeaver Community 26.3.3 and the Eclipse 4.42 platform repository.

```powershell
Push-Location dbeaver-plugin
mvn clean verify
Pop-Location
```

The build runs the plug-in contract tests and creates a versioned JAR under `dbeaver-plugin\bundle\target`. Copy that JAR into the `dropins` directory of a DBeaver Community installation and restart DBeaver. Open **Window → Show View → Other → MySQL Query Assistant**. To remove it, delete the JAR from `dropins` and restart.

The extension uses DBeaver's runtime `org.jkiss.dbeaver.model` metadata API. Maven tests cover the local API client and selected-schema serialization, but do not launch a graphical DBeaver instance or connect to a live database; the target is DBeaver Community 26.3.3.

Start the local backend as described above before generating a draft. The endpoint field defaults to `http://127.0.0.1:8000/api/generate`; only HTTP loopback URLs using that API path are accepted. Optional context is sent as part of the goal, so do not include sensitive information. The extension does not send database credentials, connection settings, or table contents.

## Tests

Run the focused tests from the repository root:

```powershell
$env:PYTHONPATH = "src"
python -m unittest discover -s tests -v
```

Python tests use a stub LLM client and do not call an external provider. DBeaver plug-in tests use a loopback mock HTTP server and do not require a database or the LLM provider.

## Privacy and safety

- Provider credentials stay in the backend process; `.env` is ignored by Git.
- The goal and supplied schema are sent to the configured LLM provider. Choose a provider appropriate for that data.
- The API does not log request bodies, goals, schema, or generation prompts.
- The local server binds only to loopback by default.
- Generated SQL is a draft for human review only. The backend has no database driver and never executes it.