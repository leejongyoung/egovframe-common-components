"""두 포크의 보안 모듈만 빌드하고 JUnit 실행 목록과 Java 17 바이트코드를 확인합니다."""
import argparse
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
COMMON = HERE.parents[1]
RUNTIME = COMMON.parent / 'egovframe-runtime'
STARTER = RUNTIME / 'Boot/org.egovframe.boot.starter.security'
FDL = RUNTIME / 'Foundation/org.egovframe.rte.fdl.security'

# Boot 공개 BOM의 값입니다. 실행환경 부모의 버전 속성만 이 Maven 프로세스에서 교체합니다.
VERSIONS = {
    '4.1.4': ('7.0.12', '7.1.4', '6.0.3', '1.17.4', '1.7.4', '7.1.4'),
    '4.2.1': ('7.1.1', '7.2.1', '6.1.3', '1.18.1', '1.8.1', '7.2.1'),
}


def verify(module, tests, framework, security, boot):
    expected = {p.stem for p in tests.rglob('*Test.java')}
    if module == HERE / 'consumer':
        expected.add('EgovSpringSecurityLoginFilterTest')
    reports = [ET.parse(p).getroot() for p in (module / 'target/surefire-reports').glob('TEST-*.xml')]
    found = {suite.get('name').split('.')[-1].split('$')[0] for suite in reports}
    if not reports or expected - found:
        raise SystemExit(f'{module.name}: 누락된 테스트 {sorted(expected - found)}')
    cases = [case for suite in reports for case in suite.findall('testcase')]
    if not cases or any(case.find('skipped') is not None for case in cases):
        raise SystemExit(f'{module.name}: 실행되지 않은 테스트가 있습니다.')
    props = {p.get('name'): p.get('value') for p in reports[0].findall('properties/property')}
    jars = [Path(p).name for p in props['java.class.path'].split(':') if p.endswith('.jar')]
    for prefix, version in [('spring-security-', security), ('spring-boot-', boot), ('spring-', framework)]:
        matching = [jar for jar in jars if jar.startswith(prefix)]
        if prefix == 'spring-':
            matching = [jar for jar in matching if not jar.startswith(('spring-security-', 'spring-boot-'))]
        if (not matching and (prefix != 'spring-boot-' or module == STARTER)) or any(
                not jar.endswith(f'-{version}.jar') for jar in matching):
            raise SystemExit(f'{module.name}: {prefix} {version} 불일치 {matching}')
    classes = list((module / 'target/classes').rglob('*.class'))
    if not classes:
        raise SystemExit(f'{module.name}: 컴파일 결과가 없습니다.')
    for path in classes:
        with path.open('rb') as stream:
            if int.from_bytes(stream.read(8)[6:8], 'big') != 61:
                raise SystemExit(f'Java 17 바이트코드가 아닙니다: {path}')
    print(f'{module.name}: JDK {props["java.version"]}, {len(reports)} suites, {len(cases)} passed, major 61')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('boot', choices=VERSIONS)
    boot = parser.parse_args().boot
    framework, security, junit, micrometer, tracing, integration = VERSIONS[boot]
    versions = {
        'spring.boot': boot, 'spring.framework': framework, 'spring.security': security,
        'spring.integration': integration, 'spring.batch': '6.0.7' if boot == '4.1.4' else '6.1.1',
        'junit': junit, 'micrometer': micrometer, 'micrometer.egov': micrometer,
        'micrometer.tracing': tracing, 'micrometer.tracing.egov': tracing,
        'jakarta.servlet': '6.1.0', 'jakarta.annotation': '3.0.0', 'jackson': '2.21.9',
    }
    subprocess.run(['mvn', '-B', '-ntp', '-f', str(HERE / 'pom.xml'),
                    *(f'-D{k}.version={v}' for k, v in versions.items()),
                    '-Dtest=**/security/*Test,**/security/**/*Test,EgovSpringSecurityLoginFilterTest',
                    '-Dsurefire.failIfNoSpecifiedTests=false',
                    'clean', 'package'], check=True)
    for module, tests in [(STARTER, STARTER / 'src/test/java'), (FDL, FDL / 'src/test/java'),
                          (HERE / 'consumer', COMMON / 'src/test/java/egovframework/com/security')]:
        verify(module, tests, framework, security, boot)


if __name__ == '__main__':
    main()
