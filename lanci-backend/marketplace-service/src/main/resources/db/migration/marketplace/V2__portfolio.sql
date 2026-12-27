-- Portfolio (PF-01, PF-02): a student's projects and their images. Students are referred to by id only.
-- Tags are stored comma-separated: the domain refuses commas inside a tag.

CREATE TABLE projects (
  id          uuid PRIMARY KEY,
  student_id  uuid        NOT NULL,
  title       text        NOT NULL,
  description text        NOT NULL,
  link        text,
  tags        text        NOT NULL DEFAULT '',
  visible     boolean     NOT NULL,
  created_at  timestamptz NOT NULL,
  updated_at  timestamptz NOT NULL
);
CREATE INDEX ix_projects_student ON projects (student_id, created_at DESC);

-- The file itself rests in image storage under this id; the id is random, so the address cannot be guessed.
CREATE TABLE project_images (
  id           uuid PRIMARY KEY,
  project_id   uuid        NOT NULL REFERENCES projects (id) ON DELETE CASCADE,
  content_type text        NOT NULL CHECK (content_type IN ('image/jpeg', 'image/png')),
  position     int         NOT NULL,
  created_at   timestamptz NOT NULL
);
CREATE INDEX ix_project_images_project ON project_images (project_id, position);
