-- Optional long-form body for archive entries (e.g. logs and write-ups too long for the 2000-char summary).
-- Portable between H2 (MODE=PostgreSQL) and PostgreSQL 14+.
alter table archive_entry add column body text;
