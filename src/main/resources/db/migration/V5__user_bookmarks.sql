-- Portable between H2 (MODE=PostgreSQL) and PostgreSQL 14+.
create table user_bookmark (
  user_id bigint not null references app_user(id) on delete cascade,
  topic_slug varchar(160) not null,
  created_at timestamp with time zone not null,
  primary key (user_id, topic_slug)
);
create index idx_user_bookmark_user_created on user_bookmark(user_id, created_at desc);
