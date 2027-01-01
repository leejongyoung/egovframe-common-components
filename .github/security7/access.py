"""관리 화면에서 바꾼 권한이 재시작 없이 적용되는지 인증 방식별로 확인합니다.

session은 FDL Access의 로그인·URL 판정과 CORS 사전 요청도 함께 확인합니다.
"""
import json
import secrets
import ssl
import sys
from http.cookiejar import CookieJar
from urllib.error import HTTPError
from urllib.request import HTTPCookieProcessor, HTTPSHandler, Request, build_opener

import tomcat
from tomcat import ADMIN, CONTENT, LOGIN, LOGOUT, NoRedirect, _create_member, csrf, database, request

ACTION_LOGIN = '/uat/uia/actionLogin.do'
MAIN = '/uat/uia/actionMain.do'
MESSENGER = '/cop/msg/websocketMessengerView.do'
ORIGIN = 'https://front.example.com'
DENIED = (302, LOGIN + '?auth_error=1')


class Browser:
    def __init__(self, tls):
        self.cookies = CookieJar()
        self.open = build_opener(HTTPSHandler(context=tls), HTTPCookieProcessor(self.cookies), NoRedirect()).open

    def session(self):
        return next(cookie.value for cookie in self.cookies if cookie.name == 'JSESSIONID')


def send(client, method, path, origin, **headers):
    """상태 코드, 이동할 주소와 허용된 출처를 반환합니다."""
    names = {name.replace('_', '-'): value for name, value in headers.items()}
    try:
        response = client.open(Request(tomcat.BASE_URL + path, None, {'Origin': origin, **names}, method=method), timeout=30)
    except HTTPError as error:
        response = error
    with response:
        location = response.headers.get('Location') or ''
        return response.status, location.removeprefix(tomcat.BASE_URL), response.headers.get('Access-Control-Allow-Origin')


def expect(name, actual, expected):
    if actual != expected:
        raise SystemExit(f'{name}: {actual}, expected {expected}')


def visit(name, client, path, *expected):
    expect(f'{name} {path}', send(client, 'GET', path, tomcat.BASE_URL)[:2], expected if len(expected) == 2 else (*expected, ''))


class Admin:
    """권한 관리 화면의 저장 주소만 사용하고 DB에 저장된 값을 함께 확인합니다."""

    def __init__(self, client, secured):
        self.client, self.secured = client, secured

    def save(self, path, status=200, **form):
        if self.secured:
            form['_csrf'] = csrf(request(self.client, CONTENT, 200))
        request(self.client, path, status, form=form)

    def user(self, name, role, *, dept=False, new=False):
        target = database(f"SELECT ESNTL_ID FROM COMTNGNRLMBER WHERE MBER_ID='{name}'")
        if role is None:
            self.save('/sec/drm/EgovDeptAuthorDelete.do' if dept else '/sec/rgm/EgovAuthorGroupDelete.do', userIds=target)
        else:
            form = {'userIds': target, 'authorCodes': role, 'regYns': 'N' if new else 'Y'}
            if dept:
                self.save('/sec/drm/EgovDeptAuthorInsert.do', **form)
            else:
                self.save('/sec/rgm/EgovAuthorGroupInsert.do', mberTyCodes='USR01', **form)
        saved = database(f"SELECT AUTHOR_CODE FROM COMTNEMPLYRSCRTYESTBS WHERE SCRTY_DTRMN_TRGET_ID='{target}'")
        expect(f'{name}: 저장된 권한', saved, role or '')

    def replace(self, name, screen):
        """회원을 삭제한 뒤 같은 ID로 다른 회원을 등록합니다. 세 화면 모두 일반회원(USR01)도 삭제합니다."""
        find = f"SELECT ESNTL_ID FROM COMTNGNRLMBER WHERE MBER_ID='{name}'"
        self.save(f'/uss/umt/Egov{screen}Delete.do', checkedIdForDel='USR01:' + database(find))
        expect(f'{name}: 삭제된 회원', database(find), '')
        yield
        # 연속되거나 반복된 문자 3개를 금지하는 규칙에 걸리지 않도록 이웃하지 않는 문자를 한 번씩만 씁니다.
        password = 'Aa1!' + ''.join(secrets.SystemRandom().sample('acegikmoqsuwy', 10))
        self.save('/uss/umt/EgovMberInsert.do', mberId=name, mberNm=name, password=password, password2=password,
                  passwordHint='P01', passwordCnsr='CI', zip='00000', adres='CI', areaNo='02', middleTelno='0000',
                  endTelno='0000', moblphonNo='01000000000', mberEmailAdres='ci@example.com', mberSttus='P', groupId='')
        target = database(find)
        rows = database(f"SELECT COUNT(*) FROM COMTNEMPLYRSCRTYESTBS WHERE SCRTY_DTRMN_TRGET_ID='{target}'")
        expect(f'{name}: 새 회원과 권한 행', (bool(target), rows), (True, '0'))
        yield {'user': name, 'password': password}

    def status(self, name, value):
        target = database(f"SELECT ESNTL_ID FROM COMTNGNRLMBER WHERE MBER_ID='{name}'")
        # 비밀번호는 입력값 검증에만 쓰이고 이 화면에서는 저장되지 않습니다.
        self.save('/uss/umt/EgovMberSelectUpdt.do', uniqId=target, mberId=name, mberNm=name, password='Aa1!acegik',
                  passwordHint='P01', passwordCnsr='CI', zip='00000', adres='CI', areaNo='02', middleTelno='0000',
                  endTelno='0000', moblphonNo='01000000000', mberEmailAdres='ci@example.com', mberSttus=value, groupId='')
        expect(f'{name}: 저장된 상태', database(f"SELECT MBER_STTUS FROM COMTNGNRLMBER WHERE MBER_ID='{name}'"), value)

    def pattern(self, value):
        self.save('/sec/rmt/EgovRoleUpdate.do', roleCode='ci-main', roleNm='CI main', rolePtn=value,
                  roleDc='CI', roleTyp='url', roleSort='0')
        expect('저장된 롤 패턴', database("SELECT ROLE_PTTRN FROM COMTNROLEINFO WHERE ROLE_CODE='ci-main'"), value)


def login(tls, member, landing, secured):
    client, name = Browser(tls), member['user']
    page = request(client, LOGIN, 200)
    before = client.session()
    form = {'id': name, 'password': member['password'], 'userSe': 'GNR'}
    if secured:
        form['_csrf'] = csrf(page)
    request(client, ACTION_LOGIN, 302, redirect=landing, form=form)
    if client.session() == before:
        raise SystemExit(f'{name}: 로그인한 뒤에도 세션 ID가 바뀌지 않았습니다.')
    if f'{name}({name})' not in request(client, CONTENT, 200):
        raise SystemExit(f'{name}: 로그인 사용자 표시가 일치하지 않습니다.')
    return client


def refuse_login(tls, member, secured):
    client = Browser(tls)
    form = {'id': member['user'], 'password': member['password'], 'userSe': 'GNR'}
    page = request(client, LOGIN, 200)
    if secured:
        # 로그인 필터는 이동하지 않고 로그인 화면을 바로 표시합니다.
        request(client, ACTION_LOGIN, 200, form={**form, '_csrf': csrf(page)})
    else:
        request(client, ACTION_LOGIN, 302, redirect=LOGIN, form=form)
    visit('로그인이 거부된 사용자', client, ADMIN, 302, LOGIN)


def check_refused_login(admin, name, other):
    # 메신저는 세션의 loginVO를 신원으로 쓰므로, 거부된 로그인이 이 값을 바꾸면 다른 회원으로 접속됩니다.
    form = {'id': other['user'], 'password': other['password'], 'userSe': 'GNR'}
    limited = {**form, '_csrf': csrf(request(admin, LOGIN, 200))}
    for status, redirect, values in ((403, None, form), (302, LOGIN, limited)):  # CSRF 오류, 동시 접속 제한
        request(admin, ACTION_LOGIN, status, redirect=redirect, form=values)
        for path in (CONTENT, MESSENGER):
            page = request(admin, path, 200)
            if name not in page or other['user'] in page:
                raise SystemExit(f'{path}: 거부된 로그인 뒤 사용자가 {name}이 아닙니다.')


def check_status(admin, tls):
    # 승인 상태가 아니면 새 로그인뿐 아니라 이미 로그인한 세션에서도 권한을 쓸 수 없어야 합니다.
    # 두 인증 방식이 DB 하나를 이어서 쓰므로 회원을 따로 둡니다.
    secured = admin.secured
    name = 'ciStatusSecurity' if secured else 'ciStatusSession'
    member = {'user': name, 'password': _create_member(name, 'ROLE_ADMIN')}
    admin.user(name, 'ROLE_ADMIN')
    for status in ('D', 'A'):
        client = login(tls, member, CONTENT if secured else MAIN, secured)
        admin.status(name, 'P')
        visit('상태를 바꾸지 않은 관리자', client, ADMIN, 200)
        admin.status(name, status)
        if secured:
            visit(f'{status} 상태로 바꾼 관리자', client, ADMIN, 302, CONTENT)
            visit('만료된 뒤 다시 요청한 관리자', client, ADMIN, 302, LOGIN)
        else:
            visit(f'{status} 상태로 바꾼 관리자', client, ADMIN, *DENIED)
        refuse_login(tls, member, secured)
        admin.status(name, 'P')
    visit('다시 승인한 관리자', login(tls, member, CONTENT if secured else MAIN, secured), ADMIN, 200)


def check_deleted_session(admin, tls, other):
    # 새 로그인을 거부하는 설정이므로, 삭제한 회원의 세션이 접속 중으로 남으면 같은 ID의 새 회원이 로그인하지 못합니다.
    name = 'ciDeletedAdmin'
    client = login(tls, {'user': name, 'password': _create_member(name, 'ROLE_ADMIN')}, CONTENT, True)
    for screen in ('Mber', 'Emplyr', 'Entrprs'):
        visit('삭제 전 관리자', client, ADMIN, 200)
        steps = admin.replace(name, screen)
        next(steps)
        visit(f'{screen} 화면에서 삭제한 관리자의 세션', client, ADMIN, 302, CONTENT)
        visit('만료된 뒤 다시 요청한 관리자', client, ADMIN, 302, LOGIN)
        visit('삭제하지 않은 회원', other, CONTENT, 200)
        member = next(steps)
        admin.user(name, 'ROLE_ADMIN', new=True)
        client = login(tls, member, CONTENT, True)


def check_security(admin, tls, one):
    # ci-main은 관리자에게만 연결돼 있으므로 이 롤의 패턴을 본문으로 옮기면 회원은 거부돼야 합니다.
    visit('패턴 변경 전 회원', one, CONTENT, 200)
    admin.pattern('/EgovContent[.]do')
    visit('패턴 변경 후 회원', one, CONTENT, 403)
    visit('패턴 변경 후 관리자', admin.client, CONTENT, 200)
    admin.pattern('/uat/uia/actionMain[.]do')
    visit('패턴 복원 후 회원', one, CONTENT, 200)
    visit('패턴 복원 후 회원', one, MAIN, 403)
    check_deleted_session(admin, tls, one)


def check_cors(guest):
    # 사전 요청에는 쿠키가 없습니다. 허용한 출처만 통과하고 실제 요청은 계속 로그인을 확인해야 합니다.
    preflight = {'Access_Control_Request_Method': 'POST'}
    expect('허용한 출처의 사전 요청', send(guest, 'OPTIONS', ADMIN, ORIGIN, **preflight), (200, '', ORIGIN))
    expect('허용하지 않은 출처의 사전 요청',
           send(guest, 'OPTIONS', ADMIN, 'https://other.example.com', **preflight), (403, '', None))
    expect('로그인하지 않은 실제 요청', send(guest, 'GET', ADMIN, ORIGIN)[:2], (302, LOGIN))
    visit('로그인하지 않은 사용자', guest, ADMIN, 302, LOGIN)
    expect('사전 요청이 아닌 OPTIONS', send(guest, 'OPTIONS', ADMIN, tomcat.BASE_URL)[:2], (302, LOGIN))


def check_reused_id(admin, tls, one):
    # 삭제한 관리자의 권한은 기존 세션에도, 같은 ID로 등록한 새 회원에게도 남지 않아야 합니다.
    new = False
    for screen in ('Mber', 'Emplyr', 'Entrprs'):
        admin.user('ciChromeOne', 'ROLE_ADMIN', new=new)
        visit('삭제 전 관리자', one, ADMIN, 200)
        steps = admin.replace('ciChromeOne', screen)
        next(steps)
        visit(f'{screen} 화면에서 삭제한 회원', one, ADMIN, *DENIED)
        one, new = login(tls, next(steps), MAIN, False), True
        visit('같은 ID로 등록한 회원', one, ADMIN, *DENIED)
    admin.user('ciChromeOne', 'ROLE_USER', new=True)
    visit('권한을 받은 새 회원', one, ADMIN, 403)
    return one


def check_session(admin, tls, one, two):
    expect('관리자의 다른 출처 요청', send(admin.client, 'GET', ADMIN, ORIGIN), (200, '', ORIGIN))
    # 회원은 모든 .do 주소가 허용되므로 관리자 화면은 @RequireAdmin이 403으로 거부합니다.
    for client in (one, two):
        visit('일반회원', client, ADMIN, 403)
        visit('일반회원', client, MAIN, 200)

    # 이미 로그인한 회원에게도 저장 직후 적용되고 다른 회원에게는 영향이 없어야 합니다.
    admin.user('ciChromeOne', 'ROLE_ADMIN')
    visit('관리자 권한을 받은 회원', one, ADMIN, 200)
    visit('다른 회원', two, ADMIN, 403)
    admin.user('ciChromeOne', 'ROLE_USER')
    visit('관리자 권한이 회수된 회원', one, ADMIN, 403)
    one = check_reused_id(admin, tls, one)
    admin.user('ciChromeTwo', 'ROLE_ADMIN', dept=True)
    visit('부서 화면에서 관리자 권한을 받은 회원', two, ADMIN, 200)
    admin.user('ciChromeTwo', None, dept=True)
    visit('권한이 삭제된 회원', two, ADMIN, *DENIED)

    # 연결된 롤이 없는 권한으로 URL 판정만 따로 확인합니다.
    database("INSERT INTO COMTNAUTHORINFO VALUES ('ROLE_CI', 'CI', '', CURRENT_TIMESTAMP);")
    admin.user('ciChromeTwo', 'ROLE_CI', new=True)
    visit('롤이 없는 권한', two, MAIN, *DENIED)
    admin.save('/sec/ram/EgovAuthorRoleInsert.do', 302, authorCode='ROLE_CI', roleCodes='ci-main', regYns='Y')
    visit('롤을 연결한 권한', two, MAIN, 200)
    visit('롤을 연결한 권한', two, ADMIN, *DENIED)
    admin.pattern('/moved[.]do')
    visit('패턴이 바뀐 롤', two, MAIN, *DENIED)
    admin.pattern('/uat/uia/actionMain[.]do')
    visit('패턴을 복원한 롤', two, MAIN, 200)
    admin.save('/sec/rmt/EgovRoleDelete.do', roleCode='ci-main')
    visit('삭제한 롤', two, MAIN, *DENIED)

    request(one, LOGOUT, 302, form={}, redirect=CONTENT)
    visit('로그아웃한 회원', one, ADMIN, 302, LOGIN)
    visit('로그아웃하지 않은 회원', two, ADMIN, *DENIED)
    visit('로그아웃하지 않은 관리자', admin.client, ADMIN, 200)


def main():
    certificate, tomcat.BASE_URL, mode, *tomcat.DB_CLIENT = sys.argv[1:]
    secured = mode == 'security'
    tls = ssl.create_default_context(cafile=certificate)
    if not secured:
        check_cors(Browser(tls))
    members = {member['user']: member for member in json.load(sys.stdin)}
    refuse_login(tls, {'user': 'ciChromeOne', 'password': 'wrong-password'}, secured)

    admin, one, two = (login(tls, members[name], CONTENT if secured else MAIN, secured)
                       for name in ('ciChromeAdmin', 'ciChromeOne', 'ciChromeTwo'))
    check_status(Admin(admin, secured), tls)
    if secured:
        check_refused_login(admin, 'ciChromeAdmin', members['ciChromeTwo'])
        check_security(Admin(admin, True), tls, one)
    else:
        check_session(Admin(admin, False), tls, one, two)
    print(f'Access: {mode} policy changes applied without restart')


if __name__ == '__main__':
    main()
