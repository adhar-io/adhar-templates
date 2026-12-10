# A stand-in for psql, defined as a shell function ahead of the
# db-migration-check script (tests/app_workflows_test.ts), so the script's
# decisions can be exercised without a database. It answers only the questions
# that script asks, from the STUB_* environment:
#   STUB_UP=0             every connection is refused
#   STUB_TABLES=a,b       the relations to_regclass finds
#   STUB_HISTORY=x        the migration-history tables information_schema lists
#   STUB_FLYWAY_FAILED=n  failed rows in flyway_schema_history
# A name question that arrives without its name as a psql variable (`-v t=`)
# is refused: the script must never splice a name into SQL text.
psql() {
  local sql='' t=''
  while [ $# -gt 0 ]; do
    case "$1" in
      -c) sql="$2"; shift 2 ;;
      -v) case "$2" in t=*) t="${2#t=}" ;; esac; shift 2 ;;
      *) shift ;;
    esac
  done
  [ -n "$sql" ] || sql="$(cat)"
  if [ "${STUB_UP:-1}" != 1 ]; then echo 'psql: error: connection refused' >&2; return 2; fi
  case "$sql" in
    *to_regclass*|*information_schema*) if [ -z "$t" ]; then echo "stub: a name spliced into SQL: $sql" >&2; return 9; fi ;;
  esac
  case "$sql" in
    *to_regclass*) case ",${STUB_TABLES:-}," in *",$t,"*) echo t ;; *) echo f ;; esac ;;
    *information_schema*) case ",${STUB_HISTORY:-}," in *",$t,"*) echo t ;; *) echo f ;; esac ;;
    *'count(*) from flyway_schema_history where not success'*) echo "${STUB_FLYWAY_FAILED:-0}" ;;
    *) echo stub ;;
  esac
}
sleep() { :; }
