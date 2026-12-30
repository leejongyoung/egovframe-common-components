"""CI의 임시 MySQL과 Tomcat에서 두 일반회원의 로그인과 로그아웃을 확인합니다."""
import base64
import hashlib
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
    req = Request('https://127.0.0.1:8080' + path, data, {'Accept': accept})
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


def member(name, tls):
    password = secrets.token_hex(12)
    digest = hashlib.sha256((name + password).encode()).digest()
    sql = f"""
        INSERT INTO COMTNGNRLMBER
            (MBER_ID, PASSWORD, MBER_NM, ZIP, ADRES, AREA_NO, MBER_STTUS, END_TELNO,
             MBTLNUM, MIDDLE_TELNO, ESNTL_ID, LOCK_AT, LOCK_CNT, CHG_PWD_LAST_PNTTM)
        VALUES ('{name}', '{base64.b64encode(digest).decode()}', '{name}', '00000', 'CI',
                '02', 'P', '0000', '0000', '0000', '{name}', 'N', 0, NOW());
        INSERT INTO COMTNEMPLYRSCRTYESTBS VALUES ('{name}', 'GNR', 'ROLE_USER');
    """
    subprocess.run(['docker', 'exec', '-i', 'mysql', 'sh', '-c',
                    'MYSQL_PWD="$MYSQL_PASSWORD" mysql -u"$MYSQL_USER" "$MYSQL_DATABASE"'],
                   input=sql, text=True, check=True)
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


def main():
    tls = ssl.create_default_context(cafile=sys.argv[1])
    guest = build_opener(HTTPSHandler(context=tls), NoRedirect())
    request(guest, ADMIN, 401, accept='application/json')
    request(guest, ADMIN, 302, redirect=LOGIN)
    first = member('ciMemberOne', tls)
    second = member('ciMemberTwo', tls)
    request(first, ADMIN, 403)
    request(first, LOGOUT, 403, form={})
    request(first, LOGOUT, 302, form={'_csrf': content(first, 'ciMemberOne')}, redirect=LOGIN)
    request(first, ADMIN, 401, accept='application/json')
    content(second, 'ciMemberTwo')
    print('Tomcat: JSON 401, login redirect, member 403, CSRF 403 and isolated logout passed')


if __name__ == '__main__':
    main()
