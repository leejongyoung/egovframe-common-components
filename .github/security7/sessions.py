"""같은 회원의 두 브라우저로 동시 접속 제한, 로그아웃 후 재로그인과 메신저 연결을 확인합니다."""
import base64
import secrets
import socket
import ssl
import sys
from http.cookiejar import CookieJar
from urllib.parse import urlsplit
from urllib.request import HTTPCookieProcessor, HTTPSHandler, build_opener

import tomcat
from tomcat import ADMIN, CONTENT, LOGIN, LOGOUT, NoRedirect, _create_member, content, csrf, request

MESSENGER = '/usersServerEndpoint'


class Browser:
    def __init__(self, tls):
        self.tls = tls
        self.cookies = CookieJar()
        self.open = build_opener(HTTPSHandler(context=tls), HTTPCookieProcessor(self.cookies), NoRedirect()).open

    def websocket(self, status):
        """현재 쿠키로 핸드셰이크하고 연결된 소켓을 반환합니다."""
        url = urlsplit(tomcat.BASE_URL)
        connection = self.tls.wrap_socket(socket.create_connection((url.hostname, url.port), 10),
                                          server_hostname=url.hostname)
        cookies = '; '.join(f'{cookie.name}={cookie.value}' for cookie in self.cookies)
        connection.sendall('\r\n'.join([
            f'GET {MESSENGER} HTTP/1.1', f'Host: {url.netloc}', f'Origin: {tomcat.BASE_URL}', f'Cookie: {cookies}',
            'Upgrade: websocket', 'Connection: Upgrade', 'Sec-WebSocket-Version: 13',
            f'Sec-WebSocket-Key: {base64.b64encode(secrets.token_bytes(16)).decode()}', '', '']).encode())
        stream = connection.makefile('rb')
        actual = int(stream.readline().split()[1])
        if actual != status:
            raise SystemExit(f'메신저 연결: HTTP {actual}, expected {status}')
        while stream.readline() not in (b'\r\n', b''):
            pass
        return connection, stream


def login(client, name, password, redirect):
    token = csrf(request(client, LOGIN, 200))
    request(client, '/uat/uia/actionLogin.do', 302, redirect=redirect,
            form={'id': name, 'password': password, 'userSe': 'GNR', '_csrf': token})


def assert_guest(client):
    client.websocket(302)
    request(client, ADMIN, 401, accept='application/json')
    request(client, CONTENT, 302, redirect=LOGIN)


def assert_closed(messenger):
    """메신저가 보낸 이전 메시지는 건너뛰고 종료 프레임이나 연결 종료를 확인합니다."""
    connection, stream = messenger
    connection.settimeout(10)
    try:
        while header := stream.read(2):
            if header[0] & 0x0F == 0x8:
                return
            size = header[1] & 0x7F
            if size == 126:
                size = int.from_bytes(stream.read(2), 'big')
            stream.read(size)
    except TimeoutError:
        raise SystemExit('로그아웃한 뒤에도 메신저 연결이 유지됐습니다.') from None


def main():
    certificate, tomcat.BASE_URL, mode, *tomcat.DB_CLIENT = sys.argv[1:]
    tls = ssl.create_default_context(cafile=certificate)
    name = 'ciSession' + mode.capitalize()
    password = _create_member(name, 'ROLE_USER')
    first, second = Browser(tls), Browser(tls)

    # 설정한 로그인 주소 밖에서는 올바른 비밀번호로도 인증하지 않아야 합니다.
    token = csrf(request(first, LOGIN, 200))
    request(first, '/login', 404, form={'username': 'GNR' + name, 'password': password, '_csrf': token})
    assert_guest(first)

    login(first, name, password, CONTENT)
    content(first, name)
    if mode == 'replace':
        login(second, name, password, CONTENT)
        content(second, name)
        request(first, ADMIN, 302, redirect=CONTENT)
        assert_guest(first)
        content(second, name)
    else:
        login(second, name, password, LOGIN)
        assert_guest(second)
        messenger = first.websocket(101)
        request(first, LOGOUT, 302, form={'_csrf': content(first, name)}, redirect=LOGIN)
        assert_closed(messenger)
        assert_guest(first)
        login(second, name, password, CONTENT)
        content(second, name)
    print(f'Sessions: {mode} passed')


if __name__ == '__main__':
    main()
