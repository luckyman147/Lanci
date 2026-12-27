-- marketplace-service owns its data (architecture v1.3: one database per service). Nobody else reads these
-- tables; users are referred to by id only, and "is this student verified" is asked of identity-service.

CREATE TABLE companies (
  id          uuid PRIMARY KEY,
  owner_id    uuid        NOT NULL UNIQUE,
  name        text        NOT NULL,
  sector      text        NOT NULL,
  city        text        NOT NULL,
  description text        NOT NULL,
  website     text,
  created_at  timestamptz NOT NULL,
  updated_at  timestamptz NOT NULL
);

CREATE TABLE opportunities (
  id          uuid PRIMARY KEY,
  company_id  uuid        NOT NULL REFERENCES companies (id),
  title       text        NOT NULL,
  description text        NOT NULL,
  type        text        NOT NULL CHECK (type IN ('LOGO', 'SOCIAL', 'WEB', 'PHOTO', 'PRINT', 'VIDEO')),
  mode        text        NOT NULL CHECK (mode IN ('REMOTE', 'ONSITE', 'HYBRID')),
  city        text        NOT NULL,
  budget_min  int,
  budget_max  int,
  deadline    date        NOT NULL,
  status      text        NOT NULL CHECK (status IN ('ACTIVE', 'PAUSED', 'CLOSED', 'DELETED')),
  created_at  timestamptz NOT NULL,
  updated_at  timestamptz NOT NULL,
  CHECK (budget_min IS NULL OR budget_max IS NULL OR budget_min <= budget_max)
);
CREATE INDEX ix_opportunities_browse ON opportunities (status, deadline, created_at DESC);
CREATE INDEX ix_opportunities_company ON opportunities (company_id);

-- A student's name, school and field are copied when they apply: the business sees what the student was
-- when they applied, and marketplace never has to ask identity for it again.
CREATE TABLE applications (
  id             uuid PRIMARY KEY,
  opportunity_id uuid        NOT NULL REFERENCES opportunities (id),
  student_id     uuid        NOT NULL,
  student_name   text        NOT NULL,
  school         text        NOT NULL,
  field_of_study text        NOT NULL,
  message        text        NOT NULL,
  status         text        NOT NULL CHECK (status IN ('SENT', 'SEEN', 'SHORTLISTED', 'ACCEPTED', 'DECLINED')),
  created_at     timestamptz NOT NULL,
  updated_at     timestamptz NOT NULL,
  UNIQUE (opportunity_id, student_id)
);
CREATE INDEX ix_applications_student ON applications (student_id, created_at DESC);
