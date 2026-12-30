#!/usr/bin/env bash
# generate-selfhosted-baseline.sh <directory of the history's .sql files> <baseline file to write>
#
# Migrates an empty Postgres with the Cloud's SQL history, drops everything only the Cloud owns
# (selfhosted-baseline-reduce.sql, no CASCADE), dumps what is left, puts back the source spelling of the
# definitions pg_dump does not reproduce (selfhosted-baseline-spellings.tsv), and wraps the result in the open
# roles, grants and the sequence state the history left.
# Then proves the file: a second Postgres migrated by it alone must hold the same catalogue, line for line
# (selfhosted-baseline-catalogue.sql), and the same data. A difference names its object.
# Run once, at the cut-over. The history's two Java migrations only update rows, and are not run.
set -euo pipefail

history="${1:?usage: generate-selfhosted-baseline.sh <history sql directory> <baseline file>}"
out="${2:?usage: generate-selfhosted-baseline.sh <history sql directory> <baseline file>}"
here="$(cd "$(dirname "$0")" && pwd)"
pg_image="${PG_IMAGE:-postgres:17}"
flyway_image="${FLYWAY_IMAGE:-flyway/flyway:12.4.0}"
net=axbaseline-net

remove_containers() {
	docker rm -f axbaseline-chain axbaseline-base axbaseline-flyway > /dev/null 2>&1 || true
	docker network rm "$net" > /dev/null 2>&1 || true
}
remove_containers
work="$(mktemp -d)"
trap 'remove_containers; rm -rf "$work"' EXIT

docker network create "$net" > /dev/null
for db in chain base; do
	docker run -d --name "axbaseline-$db" --network "$net" -e POSTGRES_PASSWORD=pw "$pg_image" > /dev/null
done
for db in chain base; do
	# Over TCP: the image's first-run server listens on the socket only, and restarts once initialised.
	until docker exec "axbaseline-$db" pg_isready -h 127.0.0.1 -U postgres -q; do sleep 1; done
done

migrate() { # <database container> <directory of .sql files>
	docker rm -f axbaseline-flyway > /dev/null 2>&1 || true
	docker create --name axbaseline-flyway --network "$net" "$flyway_image" \
		-url="jdbc:postgresql://$1:5432/postgres" -user=postgres -password=pw \
		-placeholders.app-password=axonia_app \
		-placeholders.backoffice-read-password=backoffice_read \
		-placeholders.communication-read-password=communication_read \
		migrate > /dev/null
	docker cp "$2/." axbaseline-flyway:/flyway/sql/
	docker start -a axbaseline-flyway
	docker rm -f axbaseline-flyway > /dev/null
}

# The session preamble pg_dump writes, which Flyway cannot run over JDBC or which differs between two dumps.
preamble='^(\\(un)?restrict |SET |SELECT pg_catalog\.set_config\(|-- Dumped (from|by) )'

# Rewrites the named CHECK constraints and partial indexes to the expression their migration wrote.
respell() {
	awk -F'\t' '
		NR == FNR { if ($0 !~ /^#/) source[$1 SUBSEP $2] = $3; next }
		{
			line = $0
			split(line, word, " ")
			if (word[1] == "CONSTRAINT" && word[3] == "CHECK" && (("constraint" SUBSEP word[2]) in source)) {
				key = "constraint" SUBSEP word[2]
				line = "    CONSTRAINT " word[2] " CHECK (" source[key] ")" (line ~ /,$/ ? "," : "")
				applied[key] = 1
			} else if (word[1] == "CREATE" && word[2] == "INDEX" && (("index" SUBSEP word[3]) in source)) {
				key = "index" SUBSEP word[3]
				sub(/ WHERE .*$/, "", line)
				line = line " WHERE (" source[key] ");"
				applied[key] = 1
			}
			print line
		}
		END {
			for (key in source) if (!(key in applied)) {
				split(key, part, SUBSEP)
				print "no " part[1] " named " part[2] " in the dump" > "/dev/stderr"
				missing = 1
			}
			exit missing
		}' "$here/selfhosted-baseline-spellings.tsv" -
}

data_of() {
	docker exec "$1" pg_dump -U postgres --data-only --column-inserts \
		--exclude-table=flyway_schema_history postgres | grep -vE "$preamble" | LC_ALL=C sort
}
catalogue_of() {
	docker exec -i "$1" psql -U postgres -d postgres -v ON_ERROR_STOP=1 -At -F '|' \
		< "$here/selfhosted-baseline-catalogue.sql"
}

migrate axbaseline-chain "$history"
docker exec -i axbaseline-chain psql -U postgres -d postgres -v ON_ERROR_STOP=1 -q \
	< "$here/selfhosted-baseline-reduce.sql"

docker exec axbaseline-chain pg_dump -U postgres --schema-only --no-owner --no-privileges \
	--exclude-table=flyway_schema_history postgres > "$work/chain.raw"
# The preamble is removed by pattern, so count what the pattern takes: a statement starting a line with SET inside
# a future view or function body would be removed too, and the dump would still look whole.
settings="$(grep -cE '^(SET |SELECT pg_catalog\.set_config\()' "$work/chain.raw" || true)"
restricts="$(grep -cE '^\\(un)?restrict ' "$work/chain.raw" || true)"
if [ "$settings" != 13 ] || [ "$restricts" != 2 ]; then
	echo "the dump's preamble is not the 13 settings and 2 restrict lines this script strips ($settings, $restricts)" >&2
	exit 1
fi
grep -vE "$preamble" "$work/chain.raw" | respell > "$work/body.sql"

data_of axbaseline-chain > "$work/chain.data"
catalogue_of axbaseline-chain > "$work/chain.catalogue"
# Sequences the history left advanced. A schema-only dump resets them, and the first id each edition issues must match.
grep -E '^SELECT pg_catalog\.setval\(' "$work/chain.data" | grep -vE ', 1, false\);$' > "$work/chain.sequences" || true

if grep -q '^INSERT ' "$work/chain.data"; then
	echo "the reduced database holds rows a schema-only baseline would lose" >&2
	exit 1
fi
if grep -q '\${' "$work/body.sql"; then
	echo "the dump holds a placeholder-shaped token Flyway would try to substitute" >&2
	exit 1
fi

version="$(basename "$out" | sed -E 's/^V([0-9]+)__.*$/\1/')"
dumped_by="$(docker exec axbaseline-chain pg_dump --version)"
mkdir -p "$(dirname "$out")"
{
	cat <<HEAD
-- =============================================================================
-- The schema of the open core at version $version, where the Self-hosted edition starts.
--
-- Generated, never written by hand and never edited: a database migrated through
-- the project's history up to version $version, reduced to the tables the open core
-- owns, and dumped with $dumped_by.
-- Every migration after it is numbered above $version and lives in db/migration.
--
-- Structure:
--   1. the two database roles the application connects as, and their default privileges
--   2. tables, sequences, constraints, indexes, row-level security and policies
--   3. the sequences the history left advanced, the column grant of the
--      tenant-discovery role, and a closing privilege sweep
--
-- The file seeds no row. An Organization, its roles and its catalogues are written
-- by the application when the Organization is founded.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Roles. The migration runs as the schema owner, which keeps DDL rights and
--    bypasses row-level security by ownership. axonia_app is the runtime role and
--    is subject to every policy below. axonia_communication_read is the
--    tenant-discovery role: it lists the Organizations and reads nothing else.
--    Both passwords are Flyway placeholders and carry no default. Write no other
--    token of that shape in this file, not even in a comment: Flyway substitutes
--    them textually and refuses one it has no value for. Each is dollar-quoted
--    with a tag of its own, inside a block with a tag of its own, so a password
--    may hold quotes, backslashes and dollar signs; only its own tag would end it.
--    Flyway does not replace a placeholder that directly follows a dollar sign, so
--    one space separates it from the opening tag, and substr drops that space.
-- -----------------------------------------------------------------------------
HEAD
	cat <<'ROLES'
DO $create_app_role$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'axonia_app') THEN
    EXECUTE format('CREATE ROLE axonia_app LOGIN PASSWORD %L',
      substr($app_password$ ${app-password}$app_password$, 2));
  END IF;
END
$create_app_role$;

GRANT USAGE ON SCHEMA public TO axonia_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT, INSERT, UPDATE, DELETE ON TABLES TO axonia_app;
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT USAGE, SELECT ON SEQUENCES TO axonia_app;

DO $create_communication_read_role$
BEGIN
  IF NOT EXISTS (SELECT FROM pg_roles WHERE rolname = 'axonia_communication_read') THEN
    EXECUTE format('CREATE ROLE axonia_communication_read LOGIN PASSWORD %L',
      substr($communication_read_password$ ${communication-read-password}$communication_read_password$, 2));
  END IF;
END
$create_communication_read_role$;

GRANT USAGE ON SCHEMA public TO axonia_communication_read;

-- -----------------------------------------------------------------------------
-- 2. Schema and row-level security.
-- -----------------------------------------------------------------------------
ROLES
	cat "$work/body.sql"
	cat <<'SEQUENCES'

-- -----------------------------------------------------------------------------
-- 3. Sequences the history left advanced, so both editions issue the same ids.
-- -----------------------------------------------------------------------------
SEQUENCES
	cat "$work/chain.sequences"
	cat <<'GRANTS'

-- -----------------------------------------------------------------------------
--    The tenant-discovery role reads three columns of one table. A row-level
--    policy above lets it see every row; this grant decides which columns.
--    The sweep covers an object created by another role than the one that ran
--    the default privileges above.
-- -----------------------------------------------------------------------------
GRANT SELECT (id, lifecycle_state, kind) ON public.organization TO axonia_communication_read;

GRANT SELECT, INSERT, UPDATE, DELETE ON ALL TABLES IN SCHEMA public TO axonia_app;
GRANT USAGE, SELECT ON ALL SEQUENCES IN SCHEMA public TO axonia_app;
GRANTS
} > "$out"

mkdir "$work/baseline"
cp "$out" "$work/baseline/"
migrate axbaseline-base "$work/baseline"
data_of axbaseline-base > "$work/base.data"
catalogue_of axbaseline-base > "$work/base.catalogue"

if ! diff "$work/chain.catalogue" "$work/base.catalogue"; then
	cat >&2 <<'WHY'
The baseline does not rebuild the catalogue the history built; each line above names the facet and the object.
For a constraint, index, policy, default or view whose expression differs, pg_dump wrote a form Postgres stores
differently when it is parsed again: add the expression as its migration wrote it to
selfhosted-baseline-spellings.tsv (and teach respell its statement form if it is not a CHECK or an index).
WHY
	exit 1
fi
diff "$work/chain.data" "$work/base.data"

echo "BASELINE_OK version=$version tables=$(grep -c '^CREATE TABLE ' "$out") policies=$(grep -c '^CREATE POLICY ' "$out") sequences=$(grep -c '^CREATE SEQUENCE ' "$out") respelled=$(grep -vc '^#' "$here/selfhosted-baseline-spellings.tsv") advanced=$(wc -l < "$work/chain.sequences" | tr -d ' ') facts=$(wc -l < "$work/chain.catalogue" | tr -d ' ') ($dumped_by)"
