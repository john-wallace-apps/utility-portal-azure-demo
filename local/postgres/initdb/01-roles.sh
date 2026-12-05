#!/bin/sh
# Local only: create the three service logins, then run the shared bootstrap (../bootstrap.sql).
# The postgres image runs this once, on an EMPTY data volume. An existing volume never re-runs it:
# remove that volume once (docs/contracts/database.md, "Local stack").
# Passwords come from env (compose passes them; local-only placeholders). They reach psql as variables,
# so the server quotes them (format %L) and this script never prints them. They are NOT secret here:
# psql's argv shows them to `ps` inside the container, and the generated CREATE ROLE text would appear in
# a server log with log_statement=ddl. Fine for published local-only values; a real password (Azure,
# NIS-34) must not follow this pattern. No `set -x`: it would print them.
set -eu

for v in ACCOUNT_DB_PASSWORD CIS_DB_PASSWORD PAYMENT_DB_PASSWORD; do
  eval "val=\${$v:-}"
  if [ -z "$val" ]; then
    echo "01-roles.sh: $v is empty; refusing to create a login without a password" >&2
    exit 1
  fi
done

psql -v ON_ERROR_STOP=1 --no-psqlrc --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v account_pw="$ACCOUNT_DB_PASSWORD" -v cis_pw="$CIS_DB_PASSWORD" -v payment_pw="$PAYMENT_DB_PASSWORD" <<'SQL'
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'account_svc', :'account_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'account_svc') \gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'cis_svc', :'cis_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'cis_svc') \gexec
SELECT format('CREATE ROLE %I LOGIN PASSWORD %L', 'payment_svc', :'payment_pw')
  WHERE NOT EXISTS (SELECT 1 FROM pg_roles WHERE rolname = 'payment_svc') \gexec
SQL

psql -v ON_ERROR_STOP=1 --no-psqlrc --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  --file /docker-entrypoint-bootstrap/bootstrap.sql
