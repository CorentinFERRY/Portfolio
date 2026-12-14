CREATE TABLE IF NOT EXISTS repository_selection (github_id BIGINT NOT NULL, CONSTRAINT pk_repository_selection PRIMARY KEY (github_id));
-- Text columns hold twice the limit in code points checked by ContentRules:
-- H2 counts UTF-16 units, and a code point takes at most two of them.
CREATE TABLE IF NOT EXISTS home_profile (
    id INT NOT NULL,
    status VARCHAR(32) NOT NULL,
    availability VARCHAR(32) NOT NULL,
    availability_note VARCHAR(160),
    location VARCHAR(160) NOT NULL,
    title VARCHAR(240) NOT NULL,
    presentation VARCHAR(4000) NOT NULL,
    email VARCHAR(508) NOT NULL,
    linkedin_url VARCHAR(510),
    cv_link VARCHAR(510),
    work_rhythm VARCHAR(400),
    CONSTRAINT pk_home_profile PRIMARY KEY (id),
    CONSTRAINT ck_home_profile_id CHECK (id = 1),
    -- CASE, not IN: under H2 2.4.240 a CHECK written with IN (or with OR,
    -- rewritten to IN) depends on the session that created it and fails once
    -- that session is closed (ADR 0019).
    CONSTRAINT ck_home_profile_status CHECK (CASE status
        WHEN 'SEEKING_APPRENTICESHIP' THEN TRUE
        WHEN 'SEEKING_JOB' THEN TRUE
        WHEN 'IN_APPRENTICESHIP' THEN TRUE
        WHEN 'EMPLOYED' THEN TRUE
        WHEN 'IN_TRAINING' THEN TRUE
        ELSE FALSE END),
    -- CASE, not IN: same H2 2.4.240 defect as above (ADR 0019).
    CONSTRAINT ck_home_profile_availability CHECK (CASE availability
        WHEN 'AVAILABLE_NOW' THEN TRUE
        WHEN 'AVAILABLE_LATER' THEN TRUE
        WHEN 'UNAVAILABLE' THEN TRUE
        ELSE FALSE END)
);
