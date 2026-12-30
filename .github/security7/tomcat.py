"""임시 DB의 매핑과 Tomcat의 세션별 인가 결과를 대조합니다."""
import base64
import hashlib
import json
from http.cookiejar import CookieJar
import re
import secrets
import ssl
import subprocess
import sys
from urllib.error import HTTPError
from urllib.parse import urlencode, urlsplit
from urllib.request import HTTPCookieProcessor, HTTPRedirectHandler, HTTPSHandler, Request, build_opener

LOGIN = '/uat/uia/egovLoginUsr.do'
CONTENT = '/EgovContent.do'
ADMIN = '/sec/ram/EgovAuthorList.do'
LOGOUT = '/uat/uia/actionLogout.do'


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, *args):
        return None


def request(client, path, status, *, form=None, redirect=None, accept='text/html'):
    data = urlencode(form).encode() if form is not None else None
    req = Request(BASE_URL + path, data, {'Accept': accept})
    try:
        response = client.open(req, timeout=30)
    except HTTPError as error:
        response = error
    with response:
        if response.status != status:
            raise SystemExit(f'{req.get_method()} {path}: HTTP {response.status}, expected {status}')
        if redirect and urlsplit(response.headers.get('Location', '')).path != redirect:
            raise SystemExit(f'{path}: expected redirect to {redirect}')
        return response.read().decode('utf-8')


def csrf(page):
    field = re.search(r'name="_csrf" value="([^"]+)"', page)
    if not field:
        raise SystemExit('JSP에 CSRF 필드가 없습니다.')
    return field.group(1)


def database(sql):
    return subprocess.run(DB_CLIENT, input=sql, stdout=subprocess.PIPE,
                          text=True, check=True).stdout.strip()


def _create_member(name, role):
    password = secrets.token_hex(10)  # 로그인 화면 입력 상한은 20자입니다.
    digest = hashlib.sha256((name + password).encode()).digest()
    # CHAR(20) 회원 키와 VARCHAR(20) 권한 키를 DB의 공백 처리와 무관하게 일치시킵니다.
    member_id = name.ljust(20, '0')
    database(f"""
        INSERT INTO COMTNGNRLMBER
            (MBER_ID, PASSWORD, MBER_NM, ZIP, ADRES, AREA_NO, MBER_STTUS, END_TELNO,
             MBTLNUM, MIDDLE_TELNO, ESNTL_ID, LOCK_AT, LOCK_CNT, CHG_PWD_LAST_PNTTM)
        VALUES ('{name}', '{base64.b64encode(digest).decode()}', '{name}', '00000', 'CI',
                '02', 'P', '0000', '0000', '0000', '{member_id}', 'N', 0, CURRENT_TIMESTAMP);
        INSERT INTO COMTNEMPLYRSCRTYESTBS VALUES ('{member_id}', 'GNR', '{role}');
    """)
    return password


def member(name, tls, role='ROLE_USER'):
    password = _create_member(name, role)
    client = build_opener(HTTPSHandler(context=tls), HTTPCookieProcessor(CookieJar()), NoRedirect())
    token = csrf(request(client, LOGIN, 200))
    request(client, '/uat/uia/actionLogin.do', 302, redirect=CONTENT,
            form={'id': name, 'password': password, 'userSe': 'GNR', '_csrf': token})
    return client


def content(client, name):
    page = request(client, CONTENT, 200)
    if f'{name}({name})' not in page:
        raise SystemExit(f'{name}: 로그인 사용자 표시가 일치하지 않습니다.')
    return csrf(page)


def check_policy_reload(admin, user):
    # 사용자 세션은 그대로 두고 관리 화면의 저장 경로를 통해서만 매핑을 변경합니다.
    path = '/uat/uia/actionMain.do'
    query = "SELECT COUNT(*) FROM COMTNAUTHORROLERELATE WHERE ROLE_CODE='ci-main' AND AUTHOR_CODE='ROLE_USER'"
    if database(query) != '0':
        raise SystemExit('재적재 검증 전 일반회원 권한이 이미 등록됐습니다.')
    request(user, path, 403)
    for flag, count, status in [('Y', '1', 200), ('N', '0', 403)]:
        request(admin, '/sec/ram/EgovAuthorRoleInsert.do', 302,
                redirect='/sec/ram/EgovAuthorRoleList.do',
                form={'_csrf': content(admin, 'ciPolicyAdmin'), 'authorCode': 'ROLE_USER',
                      'roleCodes': 'ci-main', 'regYns': flag})
        if database(query) != count:
            raise SystemExit(f'ci-main: DB 권한 매핑 변경 실패 (regYns={flag})')
        page = request(user, path, status)
        if status == 200 and 'ciMemberOne(ciMemberOne)' not in page:
            raise SystemExit('권한 등록 후 기존 회원의 본문이 표시되지 않았습니다.')
        # 같은 우선순위의 다른 관리자 경로에는 이 권한이 적용되지 않아야 합니다.
        request(user, ADMIN, 403)
    content(user, 'ciMemberOne')
    print('DB policy reload: ROLE_USER mapping 0 -> 1 -> 0, same session 403 -> 200 -> 403, admin path stayed 403')


def main():
    tls = ssl.create_default_context(cafile=CERTIFICATE)
    guest = build_opener(HTTPSHandler(context=tls), NoRedirect())
    request(guest, ADMIN, 401, accept='application/json')
    request(guest, ADMIN, 302, redirect=LOGIN)
    first = member('ciMemberOne', tls)
    second = member('ciMemberTwo', tls)
    request(first, ADMIN, 403)
    check_policy_reload(member('ciPolicyAdmin', tls, 'ROLE_ADMIN'), first)
    request(first, LOGOUT, 403, form={})
    request(first, LOGOUT, 302, form={'_csrf': content(first, 'ciMemberOne')}, redirect=LOGIN)
    request(first, ADMIN, 401, accept='application/json')
    content(second, 'ciMemberTwo')
    print('Tomcat: JSON 401, login redirect, member 403, CSRF 403 and isolated logout passed')
    accounts = [{'user': user, 'password': _create_member(user, role)} for user, role in (
        ('ciChromeAdmin', 'ROLE_ADMIN'), ('ciChromeOne', 'ROLE_USER'), ('ciChromeTwo', 'ROLE_USER'))]
    subprocess.run(['node', '.github/security7/chrome-policy.mjs', BASE_URL, DB, SPKI, *DB_CLIENT],
                   input=json.dumps(accounts), text=True, check=True)


if __name__ == '__main__':
    if sys.argv[1] == '--browser-member':
        DB_CLIENT = sys.argv[2:]
        user = 'ciMemo'.ljust(20, '0')
        print(json.dumps({'user': user, 'password': _create_member(user, 'ROLE_USER')}))
    else:
        CERTIFICATE, BASE_URL, DB, SPKI, *DB_CLIENT = sys.argv[1:]
        main()
