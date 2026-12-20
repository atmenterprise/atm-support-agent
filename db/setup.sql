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

-- Repeatable: the role is made if it's missing, and its password is set every time. psql doesn't
-- expand :'agents_password' inside $$ quotes, so the password is set outside the block.
do $$ begin
  if not exists (select from pg_roles where rolname = 'agents_service') then
    create role agents_service login;
  end if;
end $$;
alter role agents_service login password :'agents_password';

grant agents_service to current_user with set true, inherit false;
create schema if not exists agents authorization agents_service;
revoke agents_service from current_user;

alter role agents_service set search_path = agents;
revoke create on schema public from agents_service;

-- Check: all three must be false. A role it belongs to, such as neon_superuser or
-- pg_read_all_data, would let it read every table.
select has_schema_privilege('agents_service', 'public', 'create') as can_create_in_public,
       exists (select 1 from information_schema.role_table_grants
               where grantee = 'agents_service' and table_schema = 'public') as has_public_grants,
       exists (select 1 from pg_auth_members m join pg_roles r on r.oid = m.member
               where r.rolname = 'agents_service') as member_of_other_roles;
