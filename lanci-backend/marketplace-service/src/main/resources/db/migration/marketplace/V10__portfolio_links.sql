-- Links a student puts on their profile: their portfolio site, a video, a project, anything else.
-- Shown to signed-in people who browse the student's portfolio.
CREATE TABLE portfolio_links (
    id          uuid PRIMARY KEY,
    student_id  uuid        NOT NULL,
    kind        text        NOT NULL,
    label       text,
    url         text        NOT NULL,
    created_at  timestamptz NOT NULL,
    CONSTRAINT portfolio_links_kind_chk CHECK (kind IN ('PORTFOLIO', 'VIDEO', 'PROJECT', 'OTHER')),
    CONSTRAINT portfolio_links_unique UNIQUE (student_id, url)
);
CREATE INDEX portfolio_links_student_idx ON portfolio_links (student_id, created_at);
