# Pacific — Backend

**Know. Match. Act.** Pacific is an AI-native personal life navigator. A user tells the
system about themselves — their age, job, family, situation, goals, in their own words —
and Pacific continuously matches them to opportunities they'd otherwise never find:
scholarships, subsidies, grants, programs, legal rights, deadlines. It surfaces matches
*before* the window closes.

This repository is the Java backend.

---

## 1. Quick start

You need: **JDK 21**, **Maven**, **Docker** (for Postgres + Mongo), and at least one
**Gemini API key**.

```bash
# 1. Start databases (Postgres+pgvector and MongoDB)
docker compose up -d

# 2. Configure secrets
cp .env.example .env
#   edit .env: set GEMINI_API_KEYS (comma-separated) and a 32+ char JWT_SECRET

# 3. Export the env vars (or use a tool like direnv / your IDE run config)
export $(grep -v '^#' .env | xargs)

# 4. Sync dependencies and run
mvn spring-boot:run
```

The API comes up on `http://localhost:8080`. Health check: `GET /actuator/health`.

> The first `mvn` run downloads Spring Boot and the rest of the dependency tree from
> Maven Central, so it needs internet access on that first sync.

---

## 2. What's inside (architecture)

Pacific is a modular Spring Boot monolith. Each package is one bounded concern:

- **`auth` / `user`** — registration, password login, and biometric login. The biometric
  template is extracted on the client; the server only stores a *hash* of it, plus an
  optional spoken voice phrase. JWTs last 30 days.
- **`profile`** — the user's structured attributes (age, country, occupation, education,
  family, goals…). Used for fast hard-filtering during matching.
- **`memory`** — the heart of "knowing the user." Two layers:
  - *Narrative chunks*: every raw thing the user says is embedded (Gemini
    `text-embedding-004`, 768-dim) and stored in Postgres via **pgvector** for semantic
    recall.
  - *Facts*: an async LLM pass extracts atomic facts (`category / key / value /
    confidence`) from each message and merges the relevant ones into the structured
    profile.
- **`llm`** — a custom Gemini client with a **rotating API-key pool**. On HTTP 429 it cools
  that key down and retries with the next, so you can stack many free-tier keys and treat
  them as one big quota.
- **`opportunity`** — the catalog, stored in **MongoDB** because sources are wildly diverse
  and a rigid schema would fight you. Each opportunity caches its own description embedding.
- **`matching`** — a three-stage pipeline (see §4).
- **`cases`** — open problems tracked across conversations. An LLM classifier opens, bumps,
  and closes cases automatically; a scheduler nudges you about ones that have gone quiet.
- **`conversation`** — the orchestrator. For each user turn it ingests memory, analyses
  cases, then runs an **agentic loop** where the model pulls whatever data it needs through
  the search tools (see §3). REST + WebSocket.
- **`search`** — the "search engine for every reply." A registry of tools the model can
  call: `get_profile`, `search_memory`, `search_opportunities`, `list_cases`,
  `list_recommendations`.
- **`ingestion`** — the pluggable source system (see §5).
- **`notification`** — recommendations, case nudges, deadlines.

Storage split: **Postgres** (relational + vectors) for everything about the *user*;
**MongoDB** for the *opportunity catalog*.

---

## 3. The "search engine for every response"

You asked for this specifically: in every reply, the system must be able to go find any
data it needs. Rather than stuffing the whole database into the prompt, Pacific gives the
model a **tool registry** and lets it decide what to fetch.

The flow (`ConversationService`):

1. Save the user's message.
2. Fire memory ingest + case analysis.
3. Send the recent conversation to Gemini **with all tool declarations attached**.
4. If the model emits function calls, execute each tool, append the results, and call the
   model again.
5. Loop until the model returns a final text answer (capped at 6 rounds).

Adding a new capability is just implementing `SearchTool` and dropping it in — Spring
auto-registers it and the model can immediately use it.

---

## 4. The matching pipeline

`MatchingService` runs three stages so we never ask the LLM to read the whole catalog:

1. **Hard filter** — a MongoDB query on normalised eligibility (country, age band, job
   status, live deadline). Cuts thousands down to hundreds.
2. **Semantic re-rank** — cosine similarity between the user's context embedding and each
   candidate's cached embedding. Keeps the top ~50.
3. **LLM final pass** — the top candidates go to Gemini together with the user's profile and
   facts. The model decides who genuinely qualifies and writes the one-line reasoning the
   user sees. Anything it marks "no match" is dropped.

Runs per-user on demand (`POST /api/recommendations/refresh`) and for everyone nightly
(cron `03:00`, configurable).

---

## 5. The data problem (your hardest question) and how this answers it

You were right that the data is the whole game. Opportunities live across hundreds of
incompatible sources — government portals, university pages, RSS feeds, scraped HTML, APIs
— in multiple languages, and "addressing students" is only one slice. Subsidies, legal
rights, and programs for *other* groups are announced in places nobody aggregates.

Pacific's answer is to **not** try to model every source up front. Instead:

- One interface, `OpportunitySource`, defines the contract: *fetch me a list of normalised
  opportunities.* Anything that can produce opportunities implements it.
- Three ready base classes:
  - `RssOpportunitySource` — point it at a feed URL; Rome parses it.
  - `ScraperOpportunitySource` — give it a listing URL + CSS selectors; jsoup scrapes it.
  - Manual entry — admins POST opportunities directly.
- Each source is auto-discovered by Spring and polled on its own schedule. Add a country's
  grants portal by writing ~30 lines; the core never changes.
- `IngestionService` dedupes (by source + URL), re-embeds changed descriptions, and records
  every run in `ingestion_runs` for observability.

The normalisation that makes diverse data usable happens at the **edge** (in each source's
`fetch`/`parseCard`), so the matching core only ever sees clean, comparable
`Opportunity` objects. That's the trick that lets genuinely diverse data coexist.

Two example sources are included as copy-paste templates (`ingestion/sources/`). They're
disabled until you set their URL.

---

## 6. Blind spots I had to decide on (you asked me to surface these)

- **How do we even find non-obvious announcements (e.g. a subsidy for one narrow group)?**
  No single API exists. The pluggable source model is the structural answer, but it still
  needs humans/scrapers to *register* each source. Realistic path: seed a few high-value
  government + scholarship sources per country, then expand. This is an operational problem
  as much as a technical one — the architecture makes adding sources cheap, but someone
  still has to add them.
- **Eligibility is fuzzy and multilingual.** I deliberately keep a hard-filter layer (cheap,
  deterministic) *and* an LLM judgement layer (handles nuance). Pure rules miss things; pure
  LLM is slow and expensive at catalog scale. The hybrid is the compromise.
- **Diverse user data that never lines up.** Solved with the dual memory model: structured
  facts for the things that fit columns, free-form embedded narrative for everything else.
  You never lose information just because it didn't fit a schema.
- **Sensitive data** (health flags, income). Stored, because matching needs them, but they
  live in clearly-marked fields so you can add encryption/consent gating later.
- **Free-tier LLM limits.** The rotating key pool is the pragmatic answer for an early-stage
  build. Swap in a paid key and the same code keeps working.
- **Cold start.** A brand-new user has no facts, so early matches lean on whatever profile
  fields exist plus the first few messages. The system gets sharper the more the user talks.

---

## 7. API reference (the essentials)

Auth (no token needed):
- `POST /api/auth/register` — `{ email, password, language?, biometricHash?, voicePhrase? }`
- `POST /api/auth/login` — `{ email, password }`
- `POST /api/auth/login/biometric` — `{ email, biometricHash, voicePhrase? }`

Everything below needs `Authorization: Bearer <token>`:
- `GET  /api/profile/me` · `PATCH /api/profile/me`
- `POST /api/chat/send` — `{ text }` (the main entry point) · `GET /api/chat/history`
- `GET  /api/memory/facts` · `POST /api/memory/ingest` · `GET /api/memory/recall?q=`
- `GET  /api/opportunities?q=` · `GET /api/opportunities/{id}`
- `GET  /api/recommendations` · `POST /api/recommendations/refresh` ·
  `PATCH /api/recommendations/{id}/status`
- `GET  /api/cases?openOnly=true` · `POST /api/cases` · `POST /api/cases/{id}/close`
- `GET  /api/notifications?unreadOnly=true` · `GET /api/notifications/unread-count` ·
  `POST /api/notifications/{id}/read`

Admin only (`ROLE_ADMIN`):
- `GET  /api/admin/ingestion/sources` · `POST /api/admin/ingestion/run/{sourceId}` ·
  `POST /api/admin/ingestion/run-all` · `GET /api/admin/ingestion/runs`
- `POST /api/admin/ingestion/opportunities` — add one opportunity manually

WebSocket chat: connect to `ws://localhost:8080/ws/chat`, send
`{ "token": "<jwt>", "text": "..." }`, receive `{ role, content }` frames.

> To create an admin: register normally, then in Postgres
> `UPDATE users SET role='ADMIN' WHERE email='you@example.com';` and log in again.

---

## 8. Configuration

All in `src/main/resources/application.yml`, override via env vars:

| Setting | Env var | Default |
|---|---|---|
| Postgres URL | `POSTGRES_URL` | `jdbc:postgresql://localhost:5432/pacific` |
| Mongo URI | `MONGO_URI` | `mongodb://localhost:27017/pacific` |
| JWT secret (≥32 chars) | `JWT_SECRET` | dev placeholder |
| Gemini keys (comma-sep) | `GEMINI_API_KEYS` | *(empty — must set)* |
| Nightly match cron | — | `0 0 3 * * *` |
| Ingestion cron | — | `0 0 */6 * * *` |

The schema is created by **Flyway** (`db/migration/V1__init.sql`) on first boot;
Hibernate is set to `ddl-auto: none` so Flyway is the single source of truth. If you'd
rather have Hibernate verify the entities against the schema, switch it to `validate`.

---

## 9. Notes & next steps

- The app boots even without Gemini keys — it only fails on the first actual LLM call, so
  you can explore the non-AI endpoints immediately.
- pgvector's IVFFlat index is created empty; for large datasets, rebuild it after you've
  loaded data for best recall.
- Natural follow-ups: streaming token-by-token responses over the WebSocket, per-source
  rate limiting, encryption-at-rest for sensitive profile fields, and a proper
  function-response protocol for the agentic loop instead of feeding results back as text.
