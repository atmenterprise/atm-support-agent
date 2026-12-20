-- Gives the support agent its own role and schema in the portal's Neon database, with no access
-- to the portal's tables. Run once, as the database owner (for example neondb_owner):
--
--   psql "$OWNER_DATABASE_URL" -v agents_password="$(openssl rand -hex 24)" -f db/setup.sql
--
-- Then set the agent's DATABASE_URL to the same host and database, with user agents_service and
-- that password. The agent creates its table, agents.langbraid_journal, on start-up.
--
-- Create the role here, in SQL, not in the Neon Console: roles made in the Console are given
-- neon_superuser, which can read every table.

\set ON_ERROR_STOP on

create role agents_service login password :'agents_password';
create schema agents authorization agents_service;
alter role agents_service set search_path = agents;

-- The portal's tables live in public. Nothing there is granted to agents_service, and it must
-- stay that way: it may not create objects there either.
revoke create on schema public from agents_service;

-- Check: all three must be false. A role it belongs to, such as neon_superuser or
-- pg_read_all_data, would let it read every table.
select has_schema_privilege('agents_service', 'public', 'create') as can_create_in_public,
       exists (select 1 from information_schema.role_table_grants
               where grantee = 'agents_service' and table_schema = 'public') as has_public_grants,
       exists (select 1 from pg_auth_members m join pg_roles r on r.oid = m.member
               where r.rolname = 'agents_service') as member_of_other_roles;
