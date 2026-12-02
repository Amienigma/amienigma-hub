// Removes accounts created by e2e/smoke.mjs (alice_xxxxx, bob_xxxxx, eve_xxxxx) and everything they wrote,
// over Neon's HTTPS endpoint (works where outbound port 5432 is blocked).
// Usage: (cd ops && npm i) then: vercel env run -e production -- node ops/cleanup-smoke.mjs
import { neon } from "@neondatabase/serverless";
const sql = neon(process.env.DATABASE_URL_UNPOOLED || process.env.DATABASE_URL);
const U = `(select id from app_user where username ~ '^(alice|bob|eve)_[a-z0-9]{5}$')`;
const T = `(select id from forum_thread where author_id in ${U})`;
const P = `(select id from forum_post where author_id in ${U} or thread_id in ${T})`;
const C = `(select id from conversation where user_a_id in ${U} or user_b_id in ${U})`;
const before = await sql.query(`select count(*)::int n from app_user where id in ${U}`);
console.log("smoke accounts:", before[0].n);
await sql.transaction([
  sql.query(`delete from post_report where post_id in ${P} or reporter_id in ${U}`),
  sql.query(`delete from forum_post where id in ${P}`),
  sql.query(`delete from forum_thread where id in ${T}`),
  sql.query(`delete from direct_message where sender_id in ${U} or conversation_id in ${C}`),
  sql.query(`delete from conversation where id in ${C}`),
  sql.query(`delete from user_block where blocker_id in ${U} or blocked_id in ${U}`),
  sql.query(`delete from wall_post where author_id in ${U}`),
  sql.query(`delete from poll_vote where user_id in ${U}`),
  sql.query(`delete from spring_session where principal_name in (select username from app_user where id in ${U})`),
  sql.query(`delete from app_user where id in ${U}`),
  sql.query(`delete from rate_event`),
  sql.query(`delete from login_bucket`),
]);
const after = await sql.query(`select (select count(*) from app_user)::int users, (select count(*) from forum_thread)::int threads,
  (select count(*) from forum_post)::int posts, (select count(*) from direct_message)::int dms,
  (select count(*) from wall_post)::int wall, (select count(*) from poll)::int polls, (select count(*) from spring_session)::int sessions`);
console.log("remaining:", JSON.stringify(after[0]));
