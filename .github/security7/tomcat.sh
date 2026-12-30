#!/usr/bin/env bash
# 빌드한 WAR는 유지하고 각 DB에 연결할 임시 배포본만 구성합니다.
set -euo pipefail
: "${TOMCAT_JDK:?Set TOMCAT_JDK to the build JDK major version}"
war="$PWD/target/egovframe-template-common-components-5.1.0.war"
stage=$(mktemp -d)
server=
fixture=
cleanup() {
  if [[ -n $server ]]; then docker rm -f "$server" >/dev/null; fi
  if [[ -n $fixture ]]; then docker rm -fv "$fixture" >/dev/null; fi
  rm -rf "$stage"
}
trap cleanup EXIT
mkdir -p "$stage/tls" "$stage/src/main"
openssl req -x509 -newkey rsa:2048 -nodes -days 1 -subj /CN=localhost \
  -addext 'subjectAltName=IP:127.0.0.1' \
  -keyout "$stage/tls/server.key" -out "$stage/tls/server.crt"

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
        spki=$(openssl x509 -in "$stage/tls/server.crt" -pubkey -noout |
          openssl pkey -pubin -outform der | openssl dgst -sha256 -binary | openssl base64 -A)
        python3 .github/security7/tomcat.py "$stage/tls/server.crt" "$url" "$db" "$spki" "${client[@]}"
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
start "$stage/ROOT" ROOT 200 'id="loginForm"'
