-- Chat between a student and the business that accepted them. One conversation per application.
CREATE TABLE chat_messages (
  id             uuid PRIMARY KEY,
  application_id uuid        NOT NULL REFERENCES applications (id),
  sender_id      uuid        NOT NULL,
  body           text        NOT NULL CHECK (char_length(body) BETWEEN 1 AND 2000),
  created_at     timestamptz NOT NULL
);
CREATE INDEX chat_messages_by_application ON chat_messages (application_id, created_at);

-- Where each side has read up to, to count what is new for them.
CREATE TABLE chat_reads (
  application_id uuid        NOT NULL REFERENCES applications (id),
  user_id        uuid        NOT NULL,
  last_read_at   timestamptz NOT NULL,
  PRIMARY KEY (application_id, user_id)
);
