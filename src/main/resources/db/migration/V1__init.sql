-- Pacific Postgres schema
-- pgvector for semantic narrative memory + opportunity embeddings cached locally
CREATE EXTENSION IF NOT EXISTS vector;
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

-- ============================================================
-- USERS
-- ============================================================
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    email           VARCHAR(255) UNIQUE NOT NULL,
    password_hash   VARCHAR(255) NOT NULL,
    biometric_hash  VARCHAR(512),                 -- hashed face embedding from client
    voice_phrase    VARCHAR(255),                 -- phrase user reads at signup
    language        VARCHAR(8) DEFAULT 'en',      -- en, ru, uz
    role            VARCHAR(32) DEFAULT 'USER',   -- USER, ADMIN
    created_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_users_email ON users(email);

-- ============================================================
-- PROFILE (structured facts about the user used for hard filters)
-- ============================================================
CREATE TABLE profiles (
    user_id           UUID PRIMARY KEY REFERENCES users(id) ON DELETE CASCADE,
    full_name         VARCHAR(255),
    age               INT,
    gender            VARCHAR(32),
    country           VARCHAR(64),
    region            VARCHAR(128),
    city              VARCHAR(128),
    occupation        VARCHAR(128),
    job_status        VARCHAR(64),                 -- employed/unemployed/student/self_employed
    education_level   VARCHAR(64),
    field_of_study    VARCHAR(128),
    institution       VARCHAR(255),
    gpa               NUMERIC(4,2),
    income_bracket    VARCHAR(64),
    family_status     VARCHAR(64),                 -- single/married/divorced/widowed
    dependents        INT DEFAULT 0,
    languages         TEXT[],
    goals             TEXT[],
    health_flags      TEXT[],                       -- diabetes/disability/etc (sensitive)
    custom            JSONB NOT NULL DEFAULT '{}'::jsonb,
    updated_at        TIMESTAMP NOT NULL DEFAULT NOW()
);

-- ============================================================
-- FACTS (atomic facts extracted by LLM from conversations)
-- ============================================================
CREATE TABLE facts (
    id                UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id           UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    category          VARCHAR(64) NOT NULL,        -- profile/family/goal/event/preference/health
    key               VARCHAR(128) NOT NULL,
    value             TEXT NOT NULL,
    confidence        NUMERIC(3,2) DEFAULT 0.80,
    source_message_id UUID,
    extracted_at      TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_facts_user ON facts(user_id);
CREATE INDEX idx_facts_user_category ON facts(user_id, category);

-- ============================================================
-- NARRATIVE CHUNKS (raw user-told story embedded for semantic recall)
-- ============================================================
CREATE TABLE narrative_chunks (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    text        TEXT NOT NULL,
    embedding   vector(768),
    source      VARCHAR(64) DEFAULT 'chat',
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_narrative_user ON narrative_chunks(user_id);
-- IVFFlat index for fast semantic search (created after data exists for best results,
-- but creating empty for now is fine for small scale)
CREATE INDEX idx_narrative_embedding ON narrative_chunks
    USING ivfflat (embedding vector_cosine_ops) WITH (lists = 100);

-- ============================================================
-- MESSAGES (chat history)
-- ============================================================
CREATE TABLE messages (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    role        VARCHAR(16) NOT NULL,             -- user/assistant/system/tool
    content     TEXT NOT NULL,
    metadata    JSONB DEFAULT '{}'::jsonb,
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_messages_user_time ON messages(user_id, created_at DESC);

-- ============================================================
-- CASES (open problems tracked across conversations)
-- ============================================================
CREATE TABLE user_cases (
    id               UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id          UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    title            VARCHAR(255) NOT NULL,
    category         VARCHAR(64) NOT NULL,        -- university/employment/legal/finance/health/etc
    description      TEXT,
    status           VARCHAR(32) NOT NULL DEFAULT 'OPEN',  -- OPEN/IN_PROGRESS/RESOLVED/STALE
    opened_at        TIMESTAMP NOT NULL DEFAULT NOW(),
    last_activity_at TIMESTAMP NOT NULL DEFAULT NOW(),
    last_nudged_at   TIMESTAMP,
    closed_at        TIMESTAMP,
    resolution       TEXT
);
CREATE INDEX idx_cases_user_status ON user_cases(user_id, status);

-- ============================================================
-- RECOMMENDATIONS (matches surfaced to user)
-- ============================================================
CREATE TABLE recommendations (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id         UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    opportunity_id  VARCHAR(64) NOT NULL,            -- MongoDB _id as string
    score           NUMERIC(4,3),
    reasoning       TEXT,
    status          VARCHAR(32) DEFAULT 'NEW',       -- NEW/VIEWED/DISMISSED/APPLIED/WON
    surfaced_at     TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    UNIQUE(user_id, opportunity_id)
);
CREATE INDEX idx_recs_user_status ON recommendations(user_id, status);

-- ============================================================
-- NOTIFICATIONS
-- ============================================================
CREATE TABLE notifications (
    id          UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id     UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    type        VARCHAR(64) NOT NULL,            -- recommendation/case_nudge/deadline/system
    title       VARCHAR(255) NOT NULL,
    body        TEXT,
    payload     JSONB DEFAULT '{}'::jsonb,
    status      VARCHAR(16) DEFAULT 'UNREAD',
    created_at  TIMESTAMP NOT NULL DEFAULT NOW()
);
CREATE INDEX idx_notif_user_status ON notifications(user_id, status, created_at DESC);

-- ============================================================
-- INGESTION RUNS (ops table — track scraper/source runs)
-- ============================================================
CREATE TABLE ingestion_runs (
    id              UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    source_id       VARCHAR(128) NOT NULL,
    started_at      TIMESTAMP NOT NULL DEFAULT NOW(),
    finished_at     TIMESTAMP,
    items_added     INT DEFAULT 0,
    items_updated   INT DEFAULT 0,
    items_failed    INT DEFAULT 0,
    status          VARCHAR(32) DEFAULT 'RUNNING',
    error           TEXT
);
CREATE INDEX idx_ingestion_source ON ingestion_runs(source_id, started_at DESC);
