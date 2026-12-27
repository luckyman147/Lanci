-- Links and videos on a project (a Behance page, a YouTube video, a live site). The project keeps its one main
-- link in projects.link; these are the extra ones, shown with the project to everybody who may see it.
CREATE TABLE project_links (
    id          uuid PRIMARY KEY,
    project_id  uuid        NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
    kind        text        NOT NULL,
    url         text        NOT NULL,
    position    integer     NOT NULL,
    created_at  timestamptz NOT NULL,
    CONSTRAINT project_links_kind_chk CHECK (kind IN ('LINK', 'VIDEO')),
    CONSTRAINT project_links_unique UNIQUE (project_id, url)
);
CREATE INDEX project_links_project_idx ON project_links (project_id, position);
