# 표준프레임워크 공통컴포넌트

[![eGovFrame](https://img.shields.io/badge/eGovFrame-5.1.0-134F8C?labelColor=white&logo=data:image/svg%2Bxml;base64,PHN2ZyB4bWxucz0iaHR0cDovL3d3dy53My5vcmcvMjAwMC9zdmciIHZpZXdCb3g9IjAgMCAxNzMuMjgyIDE3My4yODIiPjxwYXRoIGZpbGw9IiNmZmYiIGQ9Ik0xNzMuMjgyIDg2LjY1YzAgNDcuODQ0LTM4Ljc5NCA4Ni42MzItODYuNjQ2IDg2LjYzMkMzOC43OTkgMTczLjI4MiAwIDEzNC40OTQgMCA4Ni42NSAwIDM4Ljc4OCAzOC43OTkgMCA4Ni42MzYgMGM0Ny44NTIgMCA4Ni42NDYgMzguNzg4IDg2LjY0NiA4Ni42NSIvPjxwYXRoIGZpbGw9IiMwMDM3NjQiIGQ9Ik0xMjcuMzg5IDgwLjU5OGMtMTMuNzkxLTkuMzY1LTMxLjQzOS01LjU0Mi00MC43MTcgOC41MzMtNy43MiAxMS43NjctMTkuNDA1IDEzLjIzNS0yMy45MDYgMTMuMjM1LTE0Ljc1MSAwLTI0LjgyNC0xMC4zNjctMjcuODE4LTIxLjA5NWgtLjAxYy0uMDM5LS4xMDgtLjA1OS0uMi0uMDktLjMwNy0uMDI1LS4xMi0uMDU2LS4yMzMtLjA4OS0uMzY2LTEuMTc3LTQuNDY3LTEuNDY3LTYuNjA5LTEuNDY3LTExLjM2OCAwLTI1LjY1IDI2LjMyMS01NC4yMTMgNjQuMjE1LTU0LjIxMyAzOC44MjkgMCA2MS4wNSAyOS41NDUgNjYuNzggNDUuOTc5LS4xMDctLjI5NS0uMjA5LS41ODEtLjI5MS0uODc3LTExLjAxNS0zMi4xMjUtNDEuNDc0LTU1LjIxNi03Ny4zNTctNTUuMjE2LTQ1LjEzIDAtODEuNzI5IDM2LjU5LTgxLjcyOSA4MS43MzkgMCA0MC4zNTEgMjkuMTA4IDc0Ljg5MSA2OS40NzkgNzQuODkxIDMyLjE5NyAwIDUzLjg0Mi0xOC4wNTIgNjMuNzU3LTQyLjkzIDUuNDUtMTMuNjE0IDEuNTk1LTI5LjYwNS0xMC43NTctMzguMDA1Ii8%2BPHBhdGggZmlsbD0iI2U0MDMyZSIgZD0iTTE2NC43ODggNjIuNTg5Yy00Ljc3Ny0xNi4wMjYtMjcuMTUzLTQ3LjU3MS02Ny4yODItNDcuNTcxLTM3Ljg5NCAwLTY0LjIxNCAyOC41NjMtNjQuMjE0IDU0LjIxMiAwIDQuNzU5LjI5IDYuOTAxIDEuNDY2IDExLjM2OC0uNDg5LTEuOTUxLS43NC0zLjkwOC0uNzQtNS44MjMgMC0yNi43MjEgMjYuNzQxLTQ1LjIyNyA1NC4yNDgtNDUuMjI3IDM3LjIxOCAwIDY3LjM4OCAzMC4xNzQgNjcuMzg4IDY3LjM5IDAgMjkuMTczLTE2Ljc4NSA1NC40MzctNDEuMTc5IDY2LjU2NXYuMDIzYzMxLjQ1NS0xMS4zOTEgNTMuOTA4LTQxLjUxMiA1My45MDgtNzYuODg0IDAtOC4zNzgtMS4xMjctMTUuNzU5LTMuNTk1LTI0LjA1MyIvPjwvc3ZnPg%3D%3D)](https://www.egovframe.go.kr)
[![Java](https://img.shields.io/badge/Java-17-007396?logo=openjdk&logoColor=white)](https://openjdk.org/)
[![Spring Framework](https://img.shields.io/badge/Spring%20Framework-7-%236DB33F?logo=spring&logoColor=white)](https://spring.io/projects/spring-framework)
[![maven](https://img.shields.io/badge/Maven-C71A36?logo=apache-maven&logoColor=white)](https://maven.apache.org/)
[![javascript](https://img.shields.io/badge/javascript-F7DF1E?logo=javascript&logoColor=black)](https://developer.mozilla.org/docs/Web/JavaScript)
[![jQuery](https://img.shields.io/badge/jquery-%230769AD.svg?logo=jquery&logoColor=white)](https://jquery.com/)
![workflow](https://github.com/eGovFramework/egovframe-common-components/actions/workflows/maven.yml/badge.svg)

## 공통컴포넌트 정의

- 공통컴포넌트는 전자정부 사업에서 응용SW 개발 시 공통적으로 활용하기 위하여, 재사용이 가능하도록 개발한 어플리케이션의 집합임
- 공통컴포넌트는 표준프레임워크 실행환경을 기반으로 MVC 아키텍처를 준수하여 설계 및 개발함
- 전자정부 사업에서 쉽게 커스터마이징하여 재사용할 수 있도록 [전자정부 표준프레임워크 포털](https://www.egovframe.go.kr)을 통해 소스코드와 가이드를 제공
<img width="1279" alt="공통컴포넌트 구성도" src="https://user-images.githubusercontent.com/51683963/230310015-5a623206-7218-4401-8598-a3f3b0cedc8a.png">

## 공통컴포넌트 구성

```
egovframe-template-common-components
  ├─k8s
  ├─script
  ├─Dockerfile, docker-compose.yml
  ├─init-crypto-key.bat, init-crypto-key.sh
  ├─pom.xml
  └─src
     ├─main
     │  ├─java/egovframework/com
     │  │  ├─cmm
     │  │  ├─cop
     │  │  ├─dam
     │  │  ├─ext
     │  │  ├─sec
     │  │  ├─ssi/syi
     │  │  ├─sts
     │  │  ├─sym
     │  │  ├─uat
     │  │  ├─uss
     │  │  └─utl
     │  ├─resources
     │  └─webapp
     ├─script
     └─test
```

### 공통컴포넌트 구성 설명

- `k8s` : Kubernetes 매니페스트(Deployment, Service)와 컨테이너 실행 가이드 ([k8s/README.md](k8s/README.md))
- `script` : 공통컴포넌트에서 지원하는 데이터베이스(mysql, oracle, altibase, tibero, cubrid, mariadb, postgres, goldilocks 8종)에 대한 전체 DDL, DML, Comment 제공
- `Dockerfile`, `docker-compose.yml` : 컨테이너 이미지 빌드(Maven · JDK 17)와 실행(Tomcat 11.0 · JRE 17) 설정
- `init-crypto-key.bat`, `init-crypto-key.sh` : 암호화 키 초기화 도구 (아래 [보안 주의사항 1](#1-crypto-암호화-키-변경-algorithmkey--algorithmkeyhash) 참조)
- `pom.xml` : Boot BOM과 실행환경 Web BOM을 사용하는 공통컴포넌트 WAR 빌드 설정
- `src/main/java/egovframework/com/cmm` : 공통으로 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/cop` : 게시판, 커뮤니티, 일정관리 같은 협업 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/dam` : 개인지식관리, 지식맵 관리 같은 디지털 자산관리 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/ext` : LDAP, Oauth 연동 같은 외부 추가 컴포넌트 클래스들로 구성
- `src/main/java/egovframework/com/sec` : 권한관리, 그룹관리, 롤관리와 같은 보안 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/ssi/syi` : 시스템연계, 연계현황관리 서비스 연계 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/sts` : 게시물통계, 사용자통계 같은 통계관리 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/sym` : 공통코드관리, 로그관리, 메뉴관리 같은 시스템관리 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/uat` : 로그인, 인증서관리 같은 통합인증 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/uss` : 회원관리, 약관관리, 정보제공/알림 같은 사용자 지원 업무에서 사용하는 클래스들로 구성
- `src/main/java/egovframework/com/utl` : 달력, 포맷/계산/변환, 유효성검증 같은 유틸리티 클래스들로 구성
- `src/main/resources` : 공통컴포넌트 코드에서 사용하는 리소스 폴더
- `src/main/webapp` : 공통컴포넌트 웹페이지 루트 폴더
- `src/script` : 공통컴포넌트에서 지원하는 데이터베이스에 대한 업무 분류별 DDL, DML 제공
- `src/test` : 단위·통합 테스트 (아래 보안 통합 빌드에서 실행)

### 개발·실행 환경

| 항목 | 버전 |
| --- | --- |
| 표준프레임워크 실행환경 | 5.1.0 |
| Java | 17 |
| Spring Boot / Framework / Security (비교 기준) | 4.1.4 / 7.0.12 / 7.1.4 |
| Spring Boot / Framework / Security (운영 후보) | 4.2.1 / 7.1.1 / 7.2.1 |
| WAS | Tomcat 11 |
| 빌드 | Maven (결과물 `target/egovframe-template-common-components-5.1.0.war`) |

이 포크는 공식 지원 조합이 아닌 전환 검증용입니다. 기존 XML 설정과 외장 Tomcat WAR 배포 방식을 유지합니다.
JDK, Maven, Python 3, Docker, LibreOffice, `pdftotext`, Google Chrome, 한글 글꼴과 Node.js 22.2 이상이 필요합니다.
이 브랜치에서는 일반 `mvn package`나 기존 Dockerfile 대신 아래 통합 빌드를 사용하세요. 공개 5.1.0과 보안 이행판은 Maven 좌표가 같지만 서로 다른 바이너리입니다. 공통컴포넌트와 나란히 별도의 `egovframe-runtime` 사본을 준비하고, 해당 커밋의 FDL과 WAR를 한 번에 빌드합니다. `mvn install`로 로컬 저장소의 배포본을 덮어쓰지 않습니다.

```sh
git clone --branch integration/security7-starters https://github.com/leejongyoung/egovframe-runtime.git ../egovframe-runtime
git -C ../egovframe-runtime switch --detach 5a5b4615d9e6cfab82220f1897c45287cc986ef3
npm install --no-save --no-package-lock --ignore-scripts playwright-core@1.66.1
export TOMCAT_JDK=17
for boot in 4.1.4 4.2.1; do
  for db in mysql postgres maria; do
    bash .github/security7/tomcat.sh "$db" "$boot"
  done
done
```

JDK 17·21·25 모두 Java 17을 대상으로 컴파일합니다. `JAVA_HOME`, `PATH`, `TOMCAT_JDK`를 같은 JDK로 맞추세요. 실행환경의 Web·Boot 부모, 스타터 4종과 동시 기동 테스트, FDL, 공통컴포넌트를 함께 빌드합니다. WAR는 보안 스타터를 중복 등록하지 않고 같은 빌드의 FDL JAR만 사용합니다.

로그인 검증에는 HTTPS가 필요합니다. CI는 실행별 임시 인증서를 신뢰하고 `web.xml`의 `Secure` 세션 쿠키 설정을 그대로 사용합니다. Tomcat 11은 빌드와 같은 JDK 17·21·25로 구동하고 시작 로그에서 실제 JVM 버전을 확인합니다.

임시 DB의 관리자 전용 경로에 관리자가 일반회원 권한을 등록한 뒤 해제합니다. DB 매핑이 0 → 1 → 0으로 바뀌고, 재로그인 없이 같은 회원의 응답이 403 → 200 → 403으로 바뀌어야 통과합니다. 같은 우선순위의 다른 관리자 경로는 계속 403이어야 합니다. 이어 한 회원이 로그아웃해도 다른 회원의 인증이 유지되는지 확인합니다.

MySQL 8.0.46, PostgreSQL 17.6, MariaDB 11.4.14 각각 저장소의 DDL·DML로 임시 DB를 초기화하고 전체 JUnit과 Tomcat HTTPS 검증을 같은 DB에서 실행합니다. 임시 포트는 루프백에만 연결하고 종료 시 컨테이너와 데이터를 폐기합니다. CI는 18개 조합의 공통컴포넌트 테스트 ID와 전체 테스트 ID를 각각 대조합니다.

두 번째 인수인 Boot 버전을 생략하면 기존 WAR의 HTTPS 검증만 실행합니다. 별도로 초기화한 로컬 테스트 DB로 JUnit을 실행할 때는 `python3 .github/security7/verify.py 4.2.1 --db postgres --port 5432`처럼 지정하세요. 기본값은 MySQL입니다.

### Chrome 권한 관리·메모 업무와 백업 복귀

최신 WAR에서 관리자와 두 일반회원이 별도 Chrome 환경으로 한 번씩 로그인합니다. 관리자가 권한관리 화면에서 `ROLE_USER`의 `ci-main`을 등록했다 해제하면 두 회원 모두 재로그인 없이 `403 → 200 → 403`으로 바뀌어야 합니다. 매 단계에서 화면·DB·두 회원의 응답과 별도 관리자 전용 주소의 403을 확인합니다. 한 회원이 로그아웃한 뒤에도 다른 회원과 관리자의 로그인이 유지돼야 합니다. 결과는 `target/chrome`에 저장합니다.

`test/common-boot4-memo-optimistic`의 CI는 앞선 18개 조합마다 Spring 6.2.19-egov.2 전환 전 WAR, 현재 WAR와 시점별 복원본을 검증합니다. 전환 전·전환 후·첫 Spring 6 복귀 시 Chrome에서 일반회원의 로그인·한글 메모 등록·검색·상세 조회·로그아웃과 프레임 메뉴·재로그인을 확인합니다. 처리되지 않은 JavaScript 예외가 한 건이라도 있으면 실패합니다.

FAQ 복원 후 일반회원이 Boot 4에서 작성한 메모의 제목·본문·시간을 수정합니다. 종료 시각이 시작보다 빠르면 저장되지 않아야 합니다. 수정한 메모를 새 DB에 복원한 뒤 삭제를 한 번 취소하고 다시 삭제합니다. Spring 6에서 삭제 후 백업을 열면 다른 메모 두 건만 남고, 삭제 직전 백업을 열면 같은 ID의 수정본도 돌아와야 합니다. `target/ops`의 `memoEdit`, `memoDelete`, `memoAbsent`, `memoRecovered` 화면과 JSON에서 확인하세요.

네 단계마다 관리자와 일반회원 두 명이 새 Chrome 환경에서 로그인합니다. 권한 변경은 재로그인 없이 반영돼야 하며 다른 회원이 로그아웃한 뒤에도 작성자에게 같은 메모가 보여야 합니다. `target/chrome`의 단계별 `policy.json`에서 작성자의 메모 ID와 권한 변경 전후의 결과를 확인하세요.

**기존 DB 전환:** 메모 쓰기를 중단하고 백업한 뒤 `script/ddl/upgrade_memo_version.sql`을 한 번 실행하세요. 기존 메모는 버전 0에서 시작합니다. 새로 설치할 때는 기본 DDL에 이미 포함되어 있습니다. 모든 서버를 함께 교체하고 열어 둔 양식은 다시 여세요. 이전 WAR는 버전을 갱신하지 않으므로 쓰기 서버를 혼용하지 마세요. 이전 WAR로 복귀하면 동시 편집 보호는 제공되지 않습니다.

같은 메모를 두 창에서 수정하면 먼저 저장된 제목·본문·일정만 남습니다. 나중에 저장하거나 오래된 상세 화면에서 삭제하면 충돌 안내(409)가 표시됩니다. 수정 초안에서 필요한 내용을 복사한 뒤 **최신 메모 보기**에서 다시 수정하세요. CI는 A→B, B→A, 두 창 병렬 제출, 최신본 재수정과 오래된 삭제를 실제 Chrome과 DB에서 대조합니다. 삭제한 메모에 대한 재수정·재삭제는 기존처럼 거절합니다. `target/ops/overlap*.json`과 화면에서 응답과 삭제 전후 백업의 Spring 6 복원 결과를 확인하세요.

두 창의 수정이 끝난 뒤와 삭제 후 오래된 두 화면에서 저장·재삭제가 거절된 뒤에는 작성자가 로그인한 모든 창을 그대로 둡니다. 관리자가 권한을 등록·해제하면 각 창에서 재로그인 없이 `403 → 200 → 403`이 보여야 합니다. 다른 회원의 목록은 비어 있어야 하고 그 회원이 로그아웃해도 작성자의 각 창에는 마지막 저장 결과가 남아야 합니다. 삭제 전후의 백업을 각각 복원한 뒤에는 새 로그인으로 다시 확인합니다. `target/chrome/overlap*/policy.json`의 `writerWindows`는 충돌에 참여한 보조 창별 응답과 메모 수입니다.

두 Spring 6 WAR에 [PR #1420](https://github.com/eGovFramework/egovframe-common-components/pull/1420)의 로그인·본문 JSP를 Maven 패키징 전에 반영합니다. 현재 WAR 소스에 포함된 두 JSP를 전용 빌드 사본으로 복사하고, WAR 내부와 실제 배포본에서 [5319302f6d](https://github.com/leejongyoung/egovframe-common-components/commit/5319302f6d9bd217e45066b550cc099217f80195)의 SHA-256과 대조합니다.

**복귀본 준비:** [기존 WAR로 복귀했을 때 MariaDB에서 권한 등록 후에도 403이 유지된 사례](https://github.com/leejongyoung/egovframe-common-components/actions/runs/52824382822)가 있습니다. 같은 공통컴포넌트 소스로 전환 전 WAR를 먼저 만들고, [runtime PR #527](https://github.com/eGovFramework/egovframe-runtime/pull/527)의 Spring 6용 FDL Security와 함께 Maven에서 복귀용 WAR를 새로 빌드합니다. 로컬 저장소의 5.1.0 배포본을 덮어쓰지 않습니다. 위 준비 절차에 더해 Python 3.11 이상과 아래 별도 사본을 사용하세요.

```sh
git clone https://github.com/leejongyoung/egovframe-common-components.git ../previous
git -C ../previous switch --detach ee591d2d971d474f2591de7c50c9179f7feb43f4
for jsp in cmm/EgovUnitContent.jsp uat/uia/EgovLoginUsr.jsp; do
  jsp_file="src/main/webapp/WEB-INF/jsp/egovframework/com/$jsp"
  cp "$jsp_file" "../previous/$jsp_file"
done
git clone --branch fix/security-interleaved-roles https://github.com/leejongyoung/egovframe-runtime.git ../rollback-runtime
git -C ../rollback-runtime switch --detach 558ebc7f2e4cf68d62e5cbe52cc8954a2da63db4
export PREVIOUS_WAR="$(mktemp -d)/previous.war"
export ROLLBACK_WAR="$PWD/../previous/target/egovframe-template-common-components-5.1.0.war"
mvn -B -ntp -f ../previous/pom.xml -DskipTests clean package
mv "$ROLLBACK_WAR" "$PREVIOUS_WAR"
mvn -B -ntp -s .github/security7/rollback-settings.xml -f .github/security7/rollback.xml -DfailIfNoTests=true clean package
bash .github/security7/tomcat.sh maria 4.2.1
```

각 WAR는 별도 경로에 풀어 DB 설정과 키만 적용하고 Tomcat에서 읽기 전용으로 사용합니다. 패키징 이후 JSP나 JAR를 교체하지 않습니다. 두 WAR의 전체 파일 목록과 파일별 SHA-256을 대조해 FDL Security 하나만 다른지, 각 WAR와 실제 배포본의 라이브러리가 같은지 검사합니다. `target/ops/recovery.json`에서 두 WAR와 FDL·JSP의 SHA-256, 파일 수, 변경 파일 목록과 라이브러리 수를 확인할 수 있습니다.

백업을 새 DB에 복원한 뒤 이전 WAR에서 권한관리와 로그아웃 분리를 다시 검증합니다. 백업에 포함된 관리자와 두 회원의 계정을 다시 만들지 않고 새 Chrome 환경에서 각각 한 번 로그인합니다. 복원본에 회원 권한을 등록한 동안에도 원본 DB에는 관리자 권한만 남아야 합니다. 권한 해제와 한 회원의 로그아웃까지 마치면 최신 WAR와 복귀한 WAR의 결과를 대조합니다. `target/chrome/restored`에서 복귀 후 화면과 결과를 확인할 수 있습니다. 서버 재시작 전 세션의 승계 여부를 검사하는 절차는 아닙니다.

전환 직전에 Tomcat을 중지하고 논리 백업을 만듭니다. 전환 후 새 DB에 복원할 때마다 테이블별 행 수와 메모·FAQ 전체 내용을 대조합니다. 복귀 후에는 기존 두 메모 조회와 새 메모 등록, 원본 불변을 확인합니다. 복원 전후와 복귀 후 쓰기를 마친 시점에 원본과 복원본 모두 `ci-main`에 `ROLE_ADMIN`만 남아야 합니다. `target/ops`에는 결과와 화면만 남깁니다. 임시 비밀번호·키·백업은 업로드하지 않습니다.

관리자가 Chrome에서 FAQ에 한글 이름의 PNG 두 개를 올린 뒤 답변을 수정하고 새 파일을 하나 더 첨부합니다. Tomcat을 중지하고 DB와 `/upload/allinone`을 각각 새 DB와 빈 볼륨에 복원합니다. 이 첫 복원본에서 파일 세 개를 다시 내려받고 기존 소형 파일 하나만 삭제합니다. 두 번째 백업과 복원은 삭제 직후의 상태를 사용합니다. Spring 6 복귀본에서 수정한 답변과 남은 두 파일을 확인하고 새 FAQ에 다른 두 파일을 등록합니다. 두 차례 모두 복원본에 쓴 내용이 원본에 반영되지 않아야 합니다.

개별 삭제한 파일은 첨부 상세 행, 다운로드 링크, 저장소에서 모두 사라져야 합니다. 반면 Spring 7에서 FAQ 게시글 전체를 삭제하면 게시글 행은 사라지고 첨부 묶음만 미사용(`USE_AT=N`)으로 바뀝니다. 남은 상세 두 행과 실제 파일 두 개는 백업에도 포함됩니다. 게시글 삭제는 파일 영구 삭제가 아닙니다.

세 번째 복원 후 Spring 6에서 삭제한 제목의 검색 결과가 비어 있는지 확인하고 다른 FAQ의 두 파일을 다시 내려받습니다. 같은 제목으로 새 글을 작성해도 글과 첨부 묶음의 ID가 새로 발급되고 새 파일만 보여야 합니다. 원본과 복원본의 DB 연결, 파일명·크기·SHA-256은 `target/ops/recovery.json`과 `target/chrome` 아래 단계별 `policy.json`에서 확인하세요. `removed`와 `recovered` 폴더에는 삭제 직후와 복귀 후 검색 결과도 남습니다.

재등록 후의 백업(`recreated`)을 별도 DB와 볼륨에 복원한 뒤 Tomcat을 중지한 상태에서 **이 시험에서 삭제한 FAQ의 미사용 첨부만** 정리합니다. 운영용 일괄 삭제 기능이 아닙니다. 정리 전 복원본(`preclean`)에서 미사용 묶음 한 개, 상세 두 행과 파일 두 개를 제거하고 원본(`untouched`)을 다시 대조합니다.

정리 후 백업(`cleaned`)은 새 DB와 빈 볼륨에 복원합니다. Spring 7과 Spring 6에서 두 글의 활성 파일 네 개를 각각 내려받습니다. `target/chrome/postclean`과 `target/chrome/fallback`에서 결과를 확인하세요. 복원 직후(`postclean`), 조회 후(`inspected`), 원본 재확인(`stable`) 모두 정리한 파일이 없어야 합니다. 반면 정리 **전** 백업을 다시 복원하면(`retained`) 미사용 파일 두 개도 돌아옵니다. 현재 저장소의 정리가 기존 백업을 변경하지는 않습니다.

마지막에는 게시글을 삭제하기 직전(`written`)의 DB와 파일 백업을 새 DB와 빈 볼륨에 복원합니다. Boot 4에서 원래 두 FAQ의 답변과 파일 네 개를 다시 확인합니다. 같은 제목으로 재등록한 글의 첨부나 앞서 개별 삭제한 파일이 섞이면 실패합니다. `target/chrome/rewound`에서 두 상세 화면과 다운로드 결과를, `target/ops/recovery.json`의 `faq_rows_sha256`에서 복원 전후 FAQ 행의 해시를 확인하세요.

`target/ops/counts`에서 39개 시점별로 183개 테이블의 행 수(`.counts`), 전체 열을 포함한 행 내용의 테이블별 SHA-256(`.rows`), 서비스 메서드별 시스템 로그 건수(`.methods`)를 확인할 수 있습니다. 같은 DB에서 백업과 복원본을 비교합니다. 행 순서는 달라도 되지만 중복 수, NULL과 빈 문자열, 바이너리 값은 같아야 합니다. 행 원문과 개별 행의 해시는 업로드하지 않습니다.

FAQ 수정(`edited`, `reopened`, `preserved`), 개별 첨부 삭제(`source`, `restored`, `unchanged`), 게시글 삭제(`removed`, `recovered`, `intact`)와 미사용 첨부 정리 전후에 원본과 복원본을 대조합니다. 정리 과정에서는 `COMTNFILE` 한 행과 `COMTNFILEDETAIL` 두 행만 줄어야 하며 나머지 181개 테이블은 내용까지 그대로여야 합니다.

## 공통컴포넌트 구동 방법

1. 개발환경 Eclipse IDE를 실행함
2. Eclipse IDE 메뉴에서 File>Import… 를 클릭하여 프로젝트를 가져옴
3. 프로젝트명을 마우스 우클릭하여 Maven > Update Project… > Force Update of Snapshots/Releases 체크 후 Update를 실행함
4. 공통컴포넌트를 설치한 프로젝트 내에 위치한 `globals.properties`(src/main/resources/egovframework/egovProps/globals.properties) 파일의 데이터베이스 정보를 설정함<img width="912" alt="데이터베이스 설정 화면 - globals.properties 파일" src="https://user-images.githubusercontent.com/51683963/230331068-72ac3ab3-df28-4ac2-a3b5-d1d2e58c6b6b.png">
5. **프로젝트 루트에서 암호화 키 초기화 도구를 실행함** — 기본 키 그대로는 어떤 화면으로 접속해도 안내 페이지만 보입니다(아래 [보안 주의사항 1](#1-crypto-암호화-키-변경-algorithmkey--algorithmkeyhash) 참조)
   - Windows: `init-crypto-key.bat` · Linux/macOS·Git Bash: `./init-crypto-key.sh`
6. `globals.properties` 파일의 인증/권한방식 정보를 설정함<img width="600" alt="인증 및 권한방식 설정 화면 - globals.properties 파일" src="https://user-images.githubusercontent.com/51683963/230331630-dd9dc884-0b83-4019-bb81-b162b729d008.png">
7. 프로젝트명을 마우스 우클릭하여 Run As > Run on Server를 실행함
8. 브라우저를 통해 공통컴포넌트 서비스를 확인함

<img width="600" alt="공통컴포넌트 서비스 실행 화면" src="https://github.com/user-attachments/assets/aad11f93-b9d2-4bcf-bf45-c06365899a5d">

### Docker / Kubernetes 로 구동

위 4 ~ 6번(데이터베이스 정보, 암호화 키 초기화, 인증/권한방식)을 마친 뒤 프로젝트 루트에서 실행합니다. 설정은 war 안에 들어가므로 바꾼 뒤에는 이미지를 다시 빌드해야 합니다.

```bash
docker compose up -d --build     # http://localhost:8080/
```

- 이미지는 `egovframe-template-common-components:5.1.0` 으로 만들어지며 Tomcat 11.0(JRE 17)에서 ROOT 컨텍스트(`/`)로 실행됩니다.
- DB 컨테이너는 포함하지 않습니다. `globals.properties` 의 DB 주소는 컨테이너에서 접근할 수 있는 주소여야 합니다(기본값 `127.0.0.1` 은 컨테이너 자신). 기동 시점에 DB 에 연결되지 않으면 애플리케이션이 배포되지 않아 모든 경로가 404 를 응답합니다.
- 단독 `docker` 실행, Kubernetes 배포(`k8s/deployment.yaml`, `k8s/service.yaml`), 헬스 체크, 볼륨 구성은 [k8s/README.md](k8s/README.md) 를 참조하십시오.

## ⚠️ 보안 주의사항 (개발 적용 전 필수 변경)

공통컴포넌트가 기본으로 제공하는 **암호화 키**와 **사용자 계정 정보**는 공개된 값입니다. 개발 환경에 적용하기 전 아래 두 가지를 반드시 변경하시기 바랍니다.

### 1. Crypto 암호화 키 변경 (`algorithmKey` / `algorithmKeyHash`)

표준프레임워크 Crypto 암호화 서비스는 **국정원 ARIA 암호화 알고리즘** 기반입니다. `egov-crypto-config.properties` 의 `algorithmKey` 기본값 `egovframe` 은 공개된 값이라, 그대로 쓰면 이 키로 암호화한 DB 비밀번호 등을 누구나 풀 수 있습니다. 변경하지 않는 것은 **우리집 도어락 비밀번호를 `1234` 초기값 그대로 사용하는 것과 동일**합니다.

**기본 키 그대로는 서비스되지 않습니다.** 애플리케이션은 기동하지만, 아래 중 하나에 해당하면 키를 초기화하기 전까지 **어떤 주소로 접속해도 "암호화 키 초기화가 필요합니다" 안내 페이지(HTTP 503)** 가 보이고 서버 로그에도 같은 안내가 남습니다. 안내 페이지는 보안상 이유와 조치 방법(키 초기화 도구 실행 → 다시 빌드·재기동)을 브라우저 언어(한국어/영어)로 설명합니다.

- `algorithmKey` 가 기본값(`egovframe`)이다 — 설정 파일 경로가 틀려 실행환경이 기본값으로 대체한 경우 포함
- `algorithmKeyHash` 가 기본 키의 해시다(키만 바꾸고 해시를 그대로 둔 경우)
- `algorithmKey` 와 `algorithmKeyHash` 가 서로 맞지 않는다

#### 키 초기화 도구 (권장)

프로젝트 루트에서 실행합니다(Maven 필요).

```
init-crypto-key.bat          (Windows 명령 프롬프트)
./init-crypto-key.sh         (Linux · macOS · Git Bash)
```

옵션 없이 실행하면 키를 **자동 생성**(권장, 무작위 43자)할지 **직접 입력**할지 묻습니다. 도구는 다음을 한 번에 처리합니다.

1. 새 키를 정하고 그 해시(`algorithmKeyHash`)를 계산합니다 — 해시는 키에서 계산되므로 직접 입력하지 않습니다.
2. `globals.properties` 의 DB 비밀번호(`Globals.*.Password`)를 옛 키로 풀어 **새 키로 다시 암호화**합니다. 키만 바꾸면 이 값들을 풀 수 없어 기동이 실패하므로 함께 바꿔야 합니다.
3. 원본을 프로젝트 루트 `crypto-key-backup/` 에 백업하고, 해당 줄만 바꾼 뒤 다시 읽어 검증합니다(실패하면 원복).

| 옵션 | 의미 |
|---|---|
| (없음) | 자동 생성 / 직접 입력을 묻는다 |
| `--generate` | 묻지 않고 자동 생성 (CI·Docker 빌드용, `-y` 와 함께) |
| `--key <값>` / 환경변수 `EGOV_CRYPTO_KEY` | 묻지 않고 이 키 사용 (명령 기록에 남지 않는 환경변수 권장) |
| `--dry-run` | 바뀔 항목만 보여 주고 파일은 쓰지 않음 |
| `-y` | 마지막 확인 질문 생략 |
| `--help` | 전체 옵션 |

- 직접 입력하는 키는 12자 이상, 영문·숫자·기호(공백·한글·역슬래시 제외), 대문자·소문자·숫자·기호 중 3가지 이상이어야 합니다.
- 입력을 받을 수 없는 환경(CI, `docker build`)에서는 기다리지 않고 바로 실패합니다. `--generate -y` 를 쓰십시오.
- 이미 초기화된 키는 다시 바꾸지 않습니다. **운영 중인 키를 바꾸면**(`--force`) 게시물 본문에 저장된 웹에디터 이미지 주소처럼 옛 키로 암호화된 데이터는 새 키로 풀리지 않으므로, 먼저 데이터 영향을 확인하십시오.
- **초기화한 두 설정 파일(`egov-crypto-config.properties`, `globals.properties`)을 공개 저장소에 커밋하지 마십시오.** 자기 프로젝트 저장소에서 아래처럼 제외하는 것을 권장합니다.

```
# .gitignore (각자의 프로젝트 저장소)
src/main/resources/egovframework/egovProps/conf/egov-crypto-config.properties
```

- 참고 자료: [Crypto 위키 가이드](https://www.egovframe.go.kr/wiki/doku.php?id=egovframework:rte5.0:fdl:crypto)

### 2. 기본 사용자 계정 비밀번호 변경

`script/dml` 의 초기 데이터에는 아래 테스트용 사용자 정보가 포함되어 있습니다. (**ID 대소문자 유의**)

| 구분 | ID | 초기 PW | 권한 | 초기 상태 |
| --- | --- | --- | --- | --- |
| 업무사용자1 | `TEST1` | `rhdxhd12` | 관리자(ROLE_ADMIN) | **사용 가능** |
| 일반사용자 | `USER` | `rhdxhd12` | 사용자 | **잠김** |
| 기업사용자 | `ENTERPRISE` | `rhdxhd12` | 사용자 | **잠김** |
| 업무사용자2 | `webmaster` | `rhdxhd12` | 관리자(ROLE_ADMIN) | **잠김** |

> 초기 비밀번호 `rhdxhd12` 는 "공통12" 를 영문 자판으로 입력한 값입니다.

모든 계정이 같은 공개 비밀번호를 쓰므로, `TEST1` 을 제외한 세 계정은 **잠긴 상태로** 들어갑니다(`script/dml` 의 `LOCK_AT = 'Y'` — 로그인 인증 제한 `Globals.login.Lock`). 잠긴 계정은 비밀번호가 맞아도 로그인되지 않습니다.

1. `TEST1` 로 로그인해 **비밀번호를 먼저 변경**합니다.
2. 다른 계정이 필요하면 `TEST1` 로 사용자관리(업무사용자 / 일반회원 / 기업회원) 화면에서 해당 계정의 **로그인 인증 제한(잠금)을 해제**하고 비밀번호를 바꾼 뒤 사용합니다.

초기 비밀번호를 쓰는 계정으로 로그인하면 첫 화면에 **닫을 수 없는 "초기 비밀번호 변경 안내" 팝업**이 뜨고, "지금 즉시 변경하기" 로 사용자 구분에 맞는 비밀번호 변경 화면으로 이동합니다. 비밀번호를 바꾸기 전에는 첫 화면에 올 때마다 다시 뜹니다.

- 판정은 DB 에 저장된 비밀번호 해시를 초기 비밀번호의 해시와 비교합니다(비밀번호는 사용자 ID 를 salt 로 한 SHA-256 이라 계정마다 계산).
- 초기 비밀번호 목록은 `globals.properties` 의 `Globals.InitialPasswords`(쉼표 구분, 기본 `rhdxhd12`)이며, 비우면 검사하지 않습니다. 사이트에서 발급하는 임시 비밀번호가 있으면 여기에 추가할 수 있습니다.

- 위 계정의 **비밀번호를 반드시 변경**하고, 사용하지 않는 계정은 **삭제**한 후 운영하시기 바랍니다.
- 개발시 초기값을 그대로 사용할 경우, 그대로 배포까지 이어져서 누구나 알고 있는 계정정보로 시스템에 접근할 수 있어 심각한 보안 위험이 발생합니다.


## 5.1.0 변경 내용

- 표준프레임워크 실행환경 5.1.0 적용 (`egovframe-web-config-parent` 5.1.0, Spring Framework 6.2.19-egov.2, Spring Security 6.5.11-egov.2)
- 암호화 키 기동 가드 및 키 초기화 도구(`init-crypto-key`) 추가 : 배포 기본 키로는 서비스되지 않음
- 초기 계정 보호 : 초기 비밀번호 변경 안내 팝업, `TEST1` 외 초기 계정 잠금
- 컨테이너 실행 설정(`Dockerfile`, `docker-compose.yml`, `k8s`) 정비

## 라이선스

- 공통컴포넌트는 [Apache License 2.0](LICENSE)으로 배포됩니다.
- 공통컴포넌트에 포함된 오픈소스소프트웨어(CKEditor, jQuery, jsTree 등 소스에 동봉된 것과 war 에 들어가는 라이브러리)의 목록과 라이선스 전문은 [`src/main/webapp/META-INF/osslicenses`](src/main/webapp/META-INF/osslicenses) 에 있습니다.
- 같은 폴더의 `license`(Apache License 2.0 전문), `readme`, `osslicenses` 는 war 와 배포 패키지의 `META-INF` 에 함께 들어갑니다. 공통컴포넌트를 수정·재배포할 때에도 이 파일들을 그대로 포함하십시오.

## 참조

1. [개발환경 다운로드](https://www.egovframe.go.kr/home/sub.do?menuNo=94)
2. [공통컴포넌트 다운로드](https://www.egovframe.go.kr/home/sub.do?menuNo=49)
