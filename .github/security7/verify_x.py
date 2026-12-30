"""X 클라이언트만 시험하고 조립한 WAR의 버전과 클래스 파일을 확인합니다."""
import argparse
import subprocess
from xml.etree import ElementTree as ET
from zipfile import ZipFile

from verify import COMMON, HERE, VERSIONS, test_ids, verify_war

parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('boot', choices=VERSIONS)
boot = parser.parse_args().boot
framework, security, junit, micrometer, tracing, batch = VERSIONS[boot]
versions = {
    'spring-boot': boot, 'spring.boot': boot, 'spring.framework': framework,
    'spring.security': security, 'spring.integration': security, 'spring.batch': batch,
    'junit': junit, 'micrometer': micrometer, 'micrometer.egov': micrometer,
    'micrometer.tracing': tracing, 'micrometer.tracing.egov': tracing,
    'jakarta.servlet': '6.1.0', 'jakarta.annotation': '3.0.0',
}
subprocess.run(['mvn', '-B', '-ntp', '-V', '-f', str(HERE / 'pom.xml'),
                '-pl', ':egovframe-template-common-components', '-am',
                *(f'-D{k}.version={v}' for k, v in versions.items()),
                '-Ptest', '-DskipTests=false', '-Dtest=EgovXRestClientTest',
                '-Dsurefire.failIfNoSpecifiedTests=false', 'clean', 'package'], check=True)
verify_war(boot, framework, security, batch)
package = 'egovframework.com.uss.ion.tir.service'
with ZipFile(next((COMMON / 'target').glob('*.war'))) as war:
    for name in ('EgovXClient', 'EgovXOAuthService', 'EgovXRestClient'):
        path = package.replace('.', '/') + '/' + name + '.class'
        if war.read('WEB-INF/classes/' + path) != (COMMON / 'target/classes' / path).read_bytes():
            raise SystemExit('WAR에 다른 클래스가 포함됐습니다: ' + name)
ids = test_ids(COMMON, 14)
if len(ids) != len(set(ids)) or any(not case.startswith(package + '.EgovXRestClientTest#') for case in ids):
    raise SystemExit('X 테스트 목록이 일치하지 않습니다.')
report = ET.parse(COMMON / f'target/surefire-reports/TEST-{package}.EgovXRestClientTest.xml')
for parent in report.iter():
    for tag in ('properties', 'system-out', 'system-err'):
        for node in parent.findall(tag):
            parent.remove(node)
report.write(COMMON / 'target/consumer-x.xml', encoding='utf-8')
