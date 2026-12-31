#!/usr/bin/env bash
# 빌드한 WAR는 유지하고 각 DB에 연결할 임시 배포본만 구성합니다.
set -euo pipefail
: "${TOMCAT_JDK:?Set TOMCAT_JDK to the build JDK major version}"
if [[ -n ${PREVIOUS_WAR:-} || -n ${ROLLBACK_WAR:-} ]]; then
  : "${PREVIOUS_WAR:?Set PREVIOUS_WAR to the original Spring 6 WAR}"
  : "${ROLLBACK_WAR:?Set ROLLBACK_WAR to the Maven-packaged rollback WAR}"
fi
war="$PWD/target/egovframe-template-common-components-5.1.0.war"
stage=$(mktemp -d)
server=
fixture=
original=
tomcat="tomcat:11.0-jdk${TOMCAT_JDK}-temurin"
uploads=
recovered=
cleanup() {
  if [[ -n $server ]]; then docker rm -f "$server" >/dev/null; fi
  if [[ -n $fixture ]]; then docker rm -fv "$fixture" >/dev/null; fi
  if [[ -n $original ]]; then docker rm -fv "$original" >/dev/null; fi
  if [[ -n $uploads ]]; then docker volume rm "$uploads" >/dev/null; fi
  if [[ -n $recovered ]]; then docker volume rm "$recovered" >/dev/null; fi
  rm -rf "$stage"
}
trap cleanup EXIT
uploads=$(docker volume create)
store=$uploads
mkdir -p "$stage/tls" "$stage/src/main"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost \
  -addext 'subjectAltName=IP:127.0.0.1' \
  -keyout "$stage/tls/server.key" -out "$stage/tls/server.crt"

check_policy() {
  node .github/security7/chrome-policy.mjs "$url" "$db" "$spki" "$@" < "$stage/policy-members.json"
}

# Tomcat이 만든 비공개 파일의 권한을 바꾸지 않고 같은 이미지에서 읽습니다.
storage() {
  local mode=$1
  shift
  docker run --rm -i --network none -v "$store:/upload/allinone:$mode" \
    -w /upload/allinone "$tomcat" "$@"
}

start() {
  server=$(docker run -d --network "$network" \
    -v "$stage/tls:/tls:ro" \
    -v "$store:/upload/allinone" \
    -v "$PWD/.github/security7/server.xml:/usr/local/tomcat/conf/server.xml:ro" \
    -v "$1:/usr/local/tomcat/webapps/$2:ro" "$tomcat")
  for attempt in {1..60}; do
    code=$(curl --cacert "$stage/tls/server.crt" -s -o "$stage/page" -w '%{http_code}' \
      --max-time 5 "$url/uat/uia/egovLoginUsr.do" || true)
    if [[ $code == "$3" ]] && grep -Fq "$4" "$stage/page"; then
      docker logs "$server" 2>&1 | grep -E 'Server version name:|JVM Version:' | tee "$stage/versions"
      grep -Eq 'Server version name:[[:space:]]+Apache Tomcat/11[.]' "$stage/versions"
      grep -Eq "JVM Version:[[:space:]]+${TOMCAT_JDK}[.]" "$stage/versions"
      echo "Login JSP: HTTP $code"
      if [[ $code == 200 ]]; then
        grep -Fq '/uat/uia/actionLogin.do' "$stage/page"
        if [[ $5 == candidate ]]; then
          python3 .github/security7/tomcat.py "$stage/tls/server.crt" "$url" "${client[@]}"
          # 세 계정은 백업 전에 한 번만 생성하며 복원 후에는 로그인 화면에서 다시 인증합니다.
          (umask 077; python3 .github/security7/tomcat.py --policy-members "${client[@]}" > "$stage/policy-members.json")
          check_policy candidate "${client[@]}"
        elif [[ $5 == restored ]]; then
          check_policy restored "${client[@]}" --source "${original_client[@]}"
        elif [[ $5 == replace || $5 == reject ]]; then
          python3 .github/security7/sessions.py "$stage/tls/server.crt" "$url" "$5" "${client[@]}"
        elif [[ $5 == security || $5 == session ]]; then
          python3 .github/security7/access.py "$stage/tls/server.crt" "$url" "$5" "${client[@]}" < "$stage/policy-members.json"
        elif [[ $5 != previous && $5 != memo* && $5 != overlap* ]]; then
          check_policy "$5" "${client[@]}"
        fi
        local member_phase=$5
        if [[ $5 == rewound ]]; then member_phase=memoEdit; fi
        if [[ $member_phase == overlap* ]]; then
          node .github/security7/browser.mjs "$url" "$db" "$member_phase" "$stage/member.json" "$spki" \
            "${client[@]}" --source "${original_client[@]}" < "$stage/policy-members.json"
        elif [[ -n ${PREVIOUS_WAR:-} && $member_phase =~ ^(previous|candidate|restored|memo.*)$ ]]; then
          node .github/security7/browser.mjs "$url" "$db" "$member_phase" "$stage/member.json" "$spki" "${client[@]}"
          if [[ $member_phase == memo* ]]; then
            check_policy "$member_phase" "$stage/member.json" "${client[@]}" --source "${original_client[@]}"
          fi
        fi
      fi
      docker rm -f "$server" >/dev/null
      server=
      return 0
    fi
    sleep 2
  done
  docker logs "$server" 2>&1 | grep -E 'SEVERE|Caused by:' | cut -c1-200
  return 1
}

# JUnit은 루프백 임시 포트로, Tomcat은 같은 네트워크의 DB로 접속합니다.
db=$1
start_db() {
  port=3306
  case "$db" in
  mysql)
    fixture=$(docker run -d -p 127.0.0.1::8080 -p "127.0.0.1::$port" \
      -e MYSQL_RANDOM_ROOT_PASSWORD=yes -e MYSQL_DATABASE=com -e MYSQL_USER=com -e MYSQL_PASSWORD=com01 \
      mysql:8.0.46 --lower-case-table-names=1 --max-connections=1000)
    client=(docker exec -i "$fixture" sh -c 'MYSQL_PWD="$MYSQL_PASSWORD" mysql -h127.0.0.1 -N -B --default-character-set=utf8mb4 -ucom com')
    ;;
  postgres)
    port=5432
    fixture=$(docker run -d -p 127.0.0.1::8080 -p "127.0.0.1::$port" -e POSTGRES_DB=com -e POSTGRES_USER=com \
      -e POSTGRES_PASSWORD=com01 -e POSTGRES_INITDB_ARGS=--encoding=UTF8 postgres:17.6-alpine -c max_connections=500)
    client=(docker exec -i "$fixture" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" psql -h 127.0.0.1 -X -qAt -v ON_ERROR_STOP=1 -U com -d com')
    ;;
  maria)
    fixture=$(docker run -d -p 127.0.0.1::8080 -p "127.0.0.1::$port" -e MARIADB_RANDOM_ROOT_PASSWORD=yes \
      -e MARIADB_DATABASE=com -e MARIADB_USER=com -e MARIADB_PASSWORD=com01 mariadb:11.4.14 \
      --lower-case-table-names=1 --max-connections=500 --character-set-server=utf8mb4 --collation-server=utf8mb4_unicode_ci)
    client=(docker exec -i "$fixture" sh -c 'MYSQL_PWD="$MARIADB_PASSWORD" mariadb -h127.0.0.1 -N -B --default-character-set=utf8mb4 -ucom com')
    ;;
  *) echo 'Expected mysql, postgres or maria' >&2; exit 2 ;;
esac
network="container:$fixture"
url="https://$(docker port "$fixture" 8080/tcp)"
for attempt in {1..60}; do
  if "${client[@]}" <<< 'SELECT 1' >/dev/null 2>&1; then break; fi
  sleep 2
done
  "${client[@]}" <<< 'SELECT 1' >/dev/null
}

start_db
if [[ -n ${PREVIOUS_WAR:-} ]]; then
  # 같은 연결에서만 보이는 전환 전 테이블로 기존 행의 이행을 먼저 검증합니다.
  migrated=$({
    sed -n '/^CREATE TABLE COMTNMEMOTODO[[:space:]]*$/,/^;/p' "../previous/script/ddl/$db/com_DDL_$db.sql" |
      sed 's/^CREATE TABLE/CREATE TEMPORARY TABLE/'
    cat <<'SQL'
INSERT INTO COMTNMEMOTODO (TODO_ID, TODO_SJ, TODO_BEGIN_TIME, TODO_END_TIME, WRTER_ID, TODO_CN, FRST_REGISTER_ID, FRST_REGIST_PNTTM)
VALUES ('migration', '이전 제목', '2026-12-310900', '2026-12-311000', 'writer', '이전 본문', 'writer', CURRENT_TIMESTAMP);
SQL
    cat script/ddl/upgrade_memo_version.sql
    echo "SELECT COUNT(*) FROM COMTNMEMOTODO WHERE TODO_ID='migration' AND TODO_SJ='이전 제목' AND TODO_CN='이전 본문' AND TODO_VERSION=0;"
  } | "${client[@]}")
  [[ $migrated == 1 ]]
  echo "Memo migration: $db, existing row preserved at version 0"
fi
"${client[@]}" < "script/ddl/$1/com_DDL_$1.sql"
"${client[@]}" < "script/dml/$1/com_DML_$1.sql"
version=$("${client[@]}" <<< 'SELECT VERSION()')
echo "Database: $1 ($version)"
if [[ -n ${2:-} ]]; then
  address=$(docker port "$fixture" "$port/tcp")
  python3 .github/security7/verify.py "$2" --db "$1" --port "${address##*:}"
fi
if [[ $1 == mysql ]]; then
  start "$war" ROOT.war 503 init-crypto-key.sh
fi
"${client[@]}" <<'SQL'
INSERT INTO COMTNROLEINFO VALUES ('ci-admin', 'CI admin', '/sec/ram/EgovAuthorList[.]do', '', 'url', '0', CURRENT_TIMESTAMP);
INSERT INTO COMTNAUTHORROLERELATE VALUES ('ROLE_ADMIN', 'ci-admin', CURRENT_TIMESTAMP);
INSERT INTO COMTNROLEINFO VALUES ('ci-main', 'CI main', '/uat/uia/actionMain[.]do', '', 'url', '0', CURRENT_TIMESTAMP);
INSERT INTO COMTNAUTHORROLERELATE VALUES ('ROLE_ADMIN', 'ci-main', CURRENT_TIMESTAMP);
SQL
unzip -q "$war" -d "$stage/ROOT"
ln -s "$stage/ROOT/WEB-INF/classes" "$stage/src/main/resources"
(cd "$stage" && java -cp 'ROOT/WEB-INF/classes:ROOT/WEB-INF/lib/*' \
  egovframework.com.cmm.crypto.EgovCryptoKeyInitializer --generate -y >/dev/null)
props="$stage/ROOT/WEB-INF/classes/egovframework/egovProps/globals.properties"
if [[ $1 != mysql ]]; then
  sed -i.bak -e "s/^Globals.DbType .*/Globals.DbType = $1/" \
    -e "s|^Globals.$1.Url=\\(.*\\):3336/com|Globals.$1.Url=\\1:3306/com|" "$props"
  rm "$props.bak"
fi
grep -Fxq "Globals.DbType = $1" "$props"
spki=$(openssl x509 -in "$stage/tls/server.crt" -pubkey -noout |
  openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | openssl base64 -A)
if [[ -z ${PREVIOUS_WAR:-} ]]; then
  start "$stage/ROOT" ROOT 200 'id="loginForm"' candidate
  # 기본값은 기존 세션을 만료하고, 설정을 켜면 새 로그인을 거부합니다.
  security="$stage/ROOT/WEB-INF/classes/egovframework/egovProps/conf/egov-security-config.properties"
  grep -Fxq 'errorIfMaximumExceeded = false' "$security"
  start "$stage/ROOT" ROOT 200 'id="loginForm"' replace
  sed -i.bak 's/^errorIfMaximumExceeded = false$/errorIfMaximumExceeded = true/' "$security"
  rm "$security.bak"
  grep -Fxq 'errorIfMaximumExceeded = true' "$security"
  start "$stage/ROOT" ROOT 200 'id="loginForm"' reject
  start "$stage/ROOT" ROOT 200 'id="loginForm"' security
  # FDL Access가 권한을 판정하는 세션 인증으로 바꾸고, 관리 화면에만 다른 출처를 허용합니다.
  servlet="$stage/ROOT/WEB-INF/config/egovframework/springmvc/egov-com-servlet.xml"
  cors='<mvc:cors><mvc:mapping path="/sec/ram/**" allowed-origins="https://front.example.com" allowed-methods="GET,POST"/></mvc:cors>'
  sed -i.bak 's/^Globals.Auth = security$/Globals.Auth = session/' "$props"
  sed -i.bak "s|<mvc:annotation-driven/>|&$cors|" "$servlet"
  rm "$props.bak" "$servlet.bak"
  grep -Fxq 'Globals.Auth = session' "$props"
  grep -Fq "$cors" "$servlet"
  start "$stage/ROOT" ROOT 200 'id="loginForm"' session
  exit 0
fi

# 각 WAR를 새 디렉터리에 풀고 실행별 DB 설정과 키만 공유합니다.
prepare_spring6() {
  local dest="$2/WEB-INF/classes/egovframework/egovProps"
  unzip -q "$1" -d "$2"
  test -f "$2/WEB-INF/lib/spring-core-6.2.19-egov.2.jar"
  cp "$props" "$dest/"
  cp "$(dirname "$props")/conf/egov-crypto-config.properties" "$dest/conf/"
}
mkdir -p target/ops
prepare_spring6 "$PREVIOUS_WAR" "$stage/previous"
python3 .github/security7/tomcat.py --browser-member "${client[@]}" > "$stage/member.json"

backup() {
  case "$db" in
    postgres)
      docker exec "$fixture" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" pg_dump -h127.0.0.1 -U com -Fc com'
      ;;
    mysql|maria)
      local tool=mysqldump
      if [[ $db == maria ]]; then tool=mariadb-dump; fi
      docker exec "$fixture" sh -c 'MYSQL_PWD="${MYSQL_PASSWORD:-$MARIADB_PASSWORD}" "$1" -h127.0.0.1 -ucom --single-transaction --quick --no-tablespaces --hex-blob --default-character-set=utf8mb4 com' sh "$tool"
      ;;
  esac
}

snapshot() {
  local schema='DATABASE()'
  if [[ $db == postgres ]]; then schema="'public'"; fi
  "${client[@]}" <<< "SELECT table_name FROM information_schema.tables WHERE table_schema=$schema AND table_type='BASE TABLE' ORDER BY table_name;" > "$stage/tables"
  [[ $(wc -l < "$stage/tables") -eq 183 ]]
  [[ $("${client[@]}" <<< "SELECT COUNT(*) FROM information_schema.views WHERE table_schema=$schema;") == 1 ]]
  while read -r table; do
    [[ $table =~ ^[A-Za-z0-9_]+$ ]] || return 1
    # psql과 MySQL 계열의 기본 열 구분자가 다르므로 한 열로 출력합니다.
    echo "SELECT CONCAT('$table', ' ', COUNT(*)) FROM $table;"
  done < "$stage/tables" | "${client[@]}" > "$stage/$1.counts"
  python3 .github/security7/row-digests.py "$db" "$stage/$1.counts" "${client[@]}" > "$stage/$1.rows"
  "${client[@]}" > "$stage/$1.methods" <<'SQL'
SELECT CONCAT(COALESCE(METHOD_NM, '-'), '|', COUNT(*))
FROM COMTNSYSLOG GROUP BY METHOD_NM ORDER BY METHOD_NM;
SQL
  "${client[@]}" <<< 'SELECT * FROM COMTNMEMOTODO ORDER BY TODO_ID;' > "$stage/$1.memo"
  "${client[@]}" <<< 'SELECT * FROM COMTNFAQINFO ORDER BY FAQ_ID;' > "$stage/$1.faq"
  "${client[@]}" > "$stage/$1.files" <<'SQL'
SELECT CONCAT(q.QESTN_SJ, '|', q.FAQ_ID, '|', f.ATCH_FILE_ID, '|', d.FILE_SN, '|',
              d.FILE_STRE_COURS, '|', d.STRE_FILE_NM, '|', d.ORIGNL_FILE_NM, '|', d.FILE_SIZE, '|', q.ANSWER_CN)
FROM COMTNFAQINFO q JOIN COMTNFILE f ON q.ATCH_FILE_ID=f.ATCH_FILE_ID
JOIN COMTNFILEDETAIL d ON f.ATCH_FILE_ID=d.ATCH_FILE_ID
WHERE f.USE_AT='Y' AND q.QESTN_SJ IN ('첨부 복구 candidate', '첨부 복구 restored')
ORDER BY q.QESTN_SJ, d.FILE_SN;
SQL
  # 게시글이 없어진 뒤에도 남는 미사용 묶음과 상세를 활성 목록과 별도로 대조합니다.
  "${client[@]}" > "$stage/$1.inactive" <<'SQL'
SELECT CONCAT(f.ATCH_FILE_ID, '|', d.FILE_SN, '|', d.FILE_STRE_COURS, '|',
              d.STRE_FILE_NM, '|', d.ORIGNL_FILE_NM, '|', d.FILE_SIZE)
FROM COMTNFILE f JOIN COMTNFILEDETAIL d ON f.ATCH_FILE_ID=d.ATCH_FILE_ID
WHERE f.USE_AT='N' AND NOT EXISTS (SELECT 1 FROM COMTNFAQINFO q WHERE q.ATCH_FILE_ID=f.ATCH_FILE_ID)
ORDER BY f.ATCH_FILE_ID, d.FILE_SN;
SQL
  storage ro sh -c 'sha256sum FAQ_*' > "$stage/$1.sha256"
  "${client[@]}" <<< "SELECT COUNT(*) FROM COMTNMEMOTODO WHERE WRTER_ID='ciMemo00000000000000';" > "$stage/$1.total"
  # 복원 후에도 관리자 매핑은 유지되고 회원에게 부여했던 권한은 없어야 합니다.
  "${client[@]}" <<< "SELECT AUTHOR_CODE FROM COMTNAUTHORROLERELATE WHERE ROLE_CODE='ci-main';" > "$stage/$1.policy"
}

compare_snapshot() {
  local part
  for part in counts rows methods memo faq files inactive sha256 policy total; do
    cmp "$stage/$1.$part" "$stage/$2.$part"
  done
}

# Tomcat을 중지한 시점별로 DB와 첨부 백업을 한 쌍으로 보관합니다.
save_checkpoint() {
  snapshot "$1"
  backup > "$stage/$1.dump"
  test -s "$stage/$1.dump"
  storage ro tar -cf - . > "$stage/$1.tar"
}

restore_archive() {
  recovered=$(docker volume create)
  store=$recovered
  storage rw tar -xf - < "$stage/$1.tar"
  original=$fixture
  original_client=("${client[@]}")
  fixture=
  start_db
  if [[ $db == postgres ]]; then
    docker exec -i "$fixture" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" pg_restore -h127.0.0.1 -U com --exit-on-error --single-transaction --no-owner -d com' < "$stage/$1.dump"
  else
    "${client[@]}" < "$stage/$1.dump"
  fi
  snapshot "$2"
  compare_snapshot "$1" "$2"
}

restore_checkpoint() {
  save_checkpoint "$1"
  restore_archive "$1" "$2"
}

check_original() (
  store=$uploads
  client=("${original_client[@]}")
  snapshot "$2"
  compare_snapshot "$1" "$2"
)

# 원본 불변 확인을 마친 복원본만 다음 백업의 원본으로 승격합니다.
promote_copy() {
  docker rm -fv "$original" >/dev/null
  original=
  docker volume rm "$uploads" >/dev/null
  uploads=$recovered
  recovered=
}

# 이 실행에서 삭제한 FAQ의 첨부만 정리합니다. Tomcat이 중지된 일회용 복원본 전용입니다.
clean_fixture() {
  local group id sn folder file rest
  local -a targets=()
  [[ -z $server && $fixture != "$original" && $store == "$recovered" && $store != "$uploads" ]]
  cut -d '|' -f 3-8 "$stage/source.files" > "$stage/deleted-group"
  cmp "$stage/deleted-group" "$stage/preclean.inactive"
  group=$(cut -d '|' -f 1 "$stage/preclean.inactive" | sort -u)
  [[ $group =~ ^FILE_[0-9]+$ ]]
  while IFS='|' read -r id sn folder file rest; do
    [[ $folder == /upload/allinone && $file =~ ^FAQ_[0-9]+$ ]]
    targets+=("$file")
  done < "$stage/preclean.inactive"
  [[ ${#targets[@]} == 2 && ${targets[0]} != "${targets[1]}" ]]
  # 다른 묶음에 같은 저장명이 있으면 삭제하지 않습니다.
  local refs
  refs=$("${client[@]}" <<< "SELECT COUNT(*) FROM COMTNFILEDETAIL WHERE STRE_FILE_NM IN ('${targets[0]}','${targets[1]}');")
  [[ $refs == 2 ]]
  "${client[@]}" <<SQL
START TRANSACTION;
DELETE FROM COMTNFILEDETAIL
WHERE ATCH_FILE_ID='$group' AND STRE_FILE_NM IN ('${targets[0]}','${targets[1]}')
  AND EXISTS (SELECT 1 FROM COMTNFILE WHERE ATCH_FILE_ID='$group' AND USE_AT='N')
  AND NOT EXISTS (SELECT 1 FROM COMTNFAQINFO WHERE ATCH_FILE_ID='$group');
DELETE FROM COMTNFILE
WHERE ATCH_FILE_ID='$group' AND USE_AT='N'
  AND NOT EXISTS (SELECT 1 FROM COMTNFAQINFO WHERE ATCH_FILE_ID='$group')
  AND NOT EXISTS (SELECT 1 FROM COMTNFILEDETAIL WHERE ATCH_FILE_ID='$group');
COMMIT;
SQL
  refs=$("${client[@]}" <<< "SELECT COUNT(*) FROM COMTNFILE WHERE ATCH_FILE_ID='$group';")
  [[ $refs == 0 ]]
  storage rw rm -- "${targets[@]}"
}

start "$stage/previous" ROOT 200 'id="loginForm"' previous
backup > "$stage/before.dump"
test -s "$stage/before.dump"
start "$stage/ROOT" ROOT 200 'id="loginForm"' candidate
restore_checkpoint edited reopened
start "$stage/ROOT" ROOT 200 'id="loginForm"' edited
check_original edited preserved

promote_copy
restore_checkpoint source restored
prepare_spring6 "$ROLLBACK_WAR" "$stage/restored"
start "$stage/restored" ROOT 200 'id="loginForm"' restored
save_checkpoint written
start "$stage/ROOT" ROOT 200 'id="loginForm"' removed
check_original source unchanged

promote_copy
restore_checkpoint removed recovered
start "$stage/restored" ROOT 200 'id="loginForm"' recovered
save_checkpoint recreated
check_original removed intact

promote_copy
restore_archive recreated preclean
clean_fixture
check_original recreated untouched

promote_copy
restore_checkpoint cleaned postclean
start "$stage/ROOT" ROOT 200 'id="loginForm"' postclean
start "$stage/restored" ROOT 200 'id="loginForm"' fallback
snapshot inspected
check_original cleaned stable

# 정리 전 백업에는 미사용 파일이, 게시글 삭제 전 백업에는 원래 게시글이 남아야 합니다.
promote_copy
restore_archive recreated retained
promote_copy
restore_archive written rewound
start "$stage/ROOT" ROOT 200 'id="loginForm"' rewound

# 일반 수정과 두 창 편집 모두 삭제 전후를 별도 DB에 복원하고 Spring 6에서 다시 엽니다.
recover_memo() {
  local prefix=$1
  promote_copy
  restore_checkpoint "${prefix}Updated" "${prefix}Reopened"
  start "$stage/ROOT" ROOT 200 'id="loginForm"' "${prefix}Delete"
  save_checkpoint "${prefix}Deleted"
  check_original "${prefix}Updated" "${prefix}Kept"

  promote_copy
  restore_archive "${prefix}Deleted" "${prefix}Gone"
  start "$stage/restored" ROOT 200 'id="loginForm"' "${prefix}Absent"
  snapshot "${prefix}Checked"
  check_original "${prefix}Deleted" "${prefix}Intact"
  promote_copy
  restore_archive "${prefix}Updated" "${prefix}Reverted"
  start "$stage/restored" ROOT 200 'id="loginForm"' "${prefix}Recovered"
  snapshot "${prefix}Read"
  check_original "${prefix}Checked" "${prefix}Stable"
}

recover_memo memo
start "$stage/ROOT" ROOT 200 'id="loginForm"' overlapEdit
recover_memo overlap
python3 .github/security7/recovery.py "$stage"
mkdir -p target/ops/counts
mv "$stage"/*.counts "$stage"/*.rows "$stage"/*.methods target/ops/counts/
python3 .github/security7/compare-counts.py
