-- What the text read from a card photo told us. Only verdicts are kept, never the text itself:
-- ocr_status READ (a card was read) or NOT_READ (nothing could be read, or OCR is off: a person decides as before);
-- name and CIN are true/false once read, and null for files that are not read (the back of the card, PDFs).
ALTER TABLE verification_documents
  ADD COLUMN ocr_status     text CHECK (ocr_status IN ('READ', 'NOT_READ')),
  ADD COLUMN ocr_name_found boolean,
  ADD COLUMN ocr_cin_found  boolean;
