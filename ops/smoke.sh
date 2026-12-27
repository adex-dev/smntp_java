#!/bin/sh
# Isolated native PostgreSQL cluster. Never connect to an application database in tests.
set -eu
export PATH="$(pg_config --bindir):$PATH"
dir=$(mktemp -d)
cleanup() {
    pg_ctl -D "$dir/pg" -m immediate stop >/dev/null 2>&1 || true
    rm -rf "$dir"
}
trap cleanup EXIT
umask 077
openssl rand -hex 24 > "$dir/pass"
port=$(python3 -c 'import socket; s=socket.socket(); s.bind(("127.0.0.1",0)); print(s.getsockname()[1])')
initdb -U delivery_test -D "$dir/pg" -A scram-sha-256 --pwfile="$dir/pass" --no-locale -E UTF8 >/dev/null
pg_ctl -D "$dir/pg" -o "-k $dir -h 127.0.0.1 -p $port" -l "$dir/pg.log" -w start
export DB_HOST=127.0.0.1 DB_PORT="$port" DB_USERNAME=delivery_test DB_NAME=postgres
export DB_PASSWORD="$(cat "$dir/pass")"
export PGPASSWORD="$DB_PASSWORD"
psql -X -h "$DB_HOST" -p "$port" -U "$DB_USERNAME" -d postgres -v ON_ERROR_STOP=1 -c 'CREATE SCHEMA delivery'
export DELIVERY_TEST_DB=ephemeral
mvn -B -ntp clean verify "$@"
