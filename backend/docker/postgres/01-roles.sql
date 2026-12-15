\set ON_ERROR_STOP on
\getenv migration_password MOZART_MIGRATION_PASSWORD
\getenv runtime_password MOZART_DB_PASSWORD

SELECT format('CREATE ROLE mozart_migration LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L', :'migration_password') \gexec
SELECT format('CREATE ROLE mozart_runtime LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS PASSWORD %L', :'runtime_password') \gexec

REVOKE CONNECT, TEMPORARY ON DATABASE mozart FROM PUBLIC;
GRANT CONNECT ON DATABASE mozart TO mozart_runtime, mozart_migration;
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA mozart AUTHORIZATION mozart_migration;
REVOKE ALL ON SCHEMA mozart FROM PUBLIC;
GRANT USAGE ON SCHEMA mozart TO mozart_runtime;
-- Future domain migrations must grant access explicitly to their own tables.
