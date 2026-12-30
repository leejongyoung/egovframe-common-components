#!/usr/bin/env bash
# 빌드한 WAR는 유지하고 각 DB에 연결할 임시 배포본만 구성합니다.
set -euo pipefail
: "${TOMCAT_JDK:?Set TOMCAT_JDK to the build JDK major version}"
war="$PWD/target/egovframe-template-common-components-5.1.0.war"
stage=$(mktemp -d)
server=
fixture=
original=
cleanup() {
  if [[ -n $server ]]; then docker rm -f "$server" >/dev/null; fi
  if [[ -n $fixture ]]; then docker rm -fv "$fixture" >/dev/null; fi
  if [[ -n $original ]]; then docker rm -fv "$original" >/dev/null; fi
  rm -rf "$stage"
}
trap cleanup EXIT
mkdir -p "$stage/tls" "$stage/src/main"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost \
  -addext 'subjectAltName=IP:127.0.0.1' \
  -keyout "$stage/tls/server.key" -out "$stage/tls/server.crt"

check_policy() {
  node .github/security7/chrome-policy.mjs "$url" "$db" "$spki" "$@" < "$stage/policy-members.json"
}

start() {
  server=$(docker run -d --network "$network" \
    -v "$stage/tls:/tls:ro" \
    -v "$PWD/.github/security7/server.xml:/usr/local/tomcat/conf/server.xml:ro" \
    -v "$1:/usr/local/tomcat/webapps/$2:ro" "tomcat:11.0-jdk${TOMCAT_JDK}-temurin")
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
        fi
        if [[ -n ${PREVIOUS_WAR:-} ]]; then
          node .github/security7/browser.mjs "$url" "$db" "$5" "$stage/member.json" "$spki" "${client[@]}"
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
  exit 0
fi

# 두 WAR는 같은 키와 DB 설정을 사용하고 실행 중인 Tomcat은 한 번에 하나만 둡니다.
mkdir -p target/ops
unzip -q "$PREVIOUS_WAR" -d "$stage/previous"
test -f "$stage/previous/WEB-INF/lib/spring-core-6.2.19-egov.2.jar"
# 원본 WAR는 그대로 두고 전환 전과 복귀 후에 같은 #1420 JSP를 사용합니다.
for jsp in WEB-INF/jsp/egovframework/com/{cmm/EgovUnitContent,uat/uia/EgovLoginUsr}.jsp; do
  cp "$stage/ROOT/$jsp" "$stage/previous/$jsp"
done
old_props="$stage/previous/WEB-INF/classes/egovframework/egovProps"
cp "$props" "$old_props/"
cp "$(dirname "$props")/conf/egov-crypto-config.properties" "$old_props/conf/"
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
  "${client[@]}" <<< 'SELECT * FROM COMTNMEMOTODO ORDER BY TODO_ID;' > "$stage/$1.memo"
  "${client[@]}" <<< "SELECT COUNT(*) FROM COMTNMEMOTODO WHERE WRTER_ID='ciMemo00000000000000';" > "$stage/$1.total"
  # 복원 후에도 관리자 매핑은 유지되고 회원에게 부여했던 권한은 없어야 합니다.
  "${client[@]}" <<< "SELECT AUTHOR_CODE FROM COMTNAUTHORROLERELATE WHERE ROLE_CODE='ci-main';" > "$stage/$1.policy"
}

start "$stage/previous" ROOT 200 'id="loginForm"' previous
backup > "$stage/before.dump"
test -s "$stage/before.dump"
start "$stage/ROOT" ROOT 200 'id="loginForm"' candidate
snapshot source
backup > "$stage/after.dump"
test -s "$stage/after.dump"

# 빈 컨테이너에 백업만 복원합니다. DDL·DML을 다시 적용하지 않습니다.
original=$fixture
original_client=("${client[@]}")
fixture=
start_db
if [[ $db == postgres ]]; then
  docker exec -i "$fixture" sh -c 'PGPASSWORD="$POSTGRES_PASSWORD" pg_restore -h127.0.0.1 -U com --exit-on-error --single-transaction --no-owner -d com' < "$stage/after.dump"
else
  "${client[@]}" < "$stage/after.dump"
fi
snapshot restored
cmp "$stage/source.counts" "$stage/restored.counts"
cmp "$stage/source.memo" "$stage/restored.memo"
# 전환 전의 FDL은 유지하고 복귀 시점에만 Spring 6용 #527을 적용합니다.
if [[ -n ${ROLLBACK_FDL:-} ]]; then
  fdl="$stage/previous/WEB-INF/lib/egovframe-rte-fdl-security-5.1.0.jar"
  test -s "$fdl"
  test -s "$ROLLBACK_FDL"
  if cmp -s "$ROLLBACK_FDL" "$fdl"; then
    echo '복귀용 FDL과 기존 배포본이 동일합니다.' >&2
    exit 1
  fi
  cp "$ROLLBACK_FDL" "$fdl"
  cmp "$ROLLBACK_FDL" "$fdl"
  echo 'Restored Spring 6 WAR: FDL Security correction applied'
fi
start "$stage/previous" ROOT 200 'id="loginForm"' restored
snapshot written
client=("${original_client[@]}")
snapshot unchanged
cmp "$stage/source.counts" "$stage/unchanged.counts"
cmp "$stage/source.memo" "$stage/unchanged.memo"
python3 .github/security7/recovery.py "$stage"
