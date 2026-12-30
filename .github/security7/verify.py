"""보안 이행판과 소비 WAR를 한 Maven 리액터에서 빌드하고 테스트 및 배포본을 대조합니다."""
import argparse
from pathlib import Path
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile

HERE = Path(__file__).resolve().parent
COMMON = HERE.parents[1]
RUNTIME = COMMON.parent / 'egovframe-runtime'
STARTER = RUNTIME / 'Boot/org.egovframe.boot.starter.security'
FDL = RUNTIME / 'Foundation/org.egovframe.rte.fdl.security'
STRING = RUNTIME / 'Foundation/org.egovframe.rte.fdl.string'
LOGGING = RUNTIME / 'Foundation/org.egovframe.rte.fdl.logging'

# 실행환경 부모의 버전 속성만 이 Maven 프로세스에서 Boot 공개 BOM에 맞춥니다.
VERSIONS = {
    '4.1.4': ('7.0.12', '7.1.4', '6.0.3', '1.17.4', '1.7.4', '6.0.7'),
    '4.2.1': ('7.1.1', '7.2.1', '6.1.3', '1.18.1', '1.8.1', '6.1.1'),
}


def test_ids(module, minimum):
    cases = []
    for report in (module / 'target/surefire-reports').glob('TEST-*.xml'):
        for case in ET.parse(report).iter('testcase'):
            if any(case.find(tag) is not None for tag in ('skipped', 'failure', 'error')):
                raise SystemExit(f'{module.name}: 테스트 미통과 {case.attrib}')
            cases.append(case.attrib['classname'] + '#' + case.attrib['name'])
    if len(cases) < minimum:
        raise SystemExit(f'{module.name}: {len(cases)}건 발견, 최소 {minimum}건 필요')
    print(f'{module.name}: {len(cases)} passed')
    return cases


def verify_war(boot, framework, security, batch):
    jar = FDL / 'target/egovframe-rte-fdl-security-5.1.0.jar'
    with ZipFile(next((COMMON / 'target').glob('*.war'))) as war:
        libs = {Path(name).name for name in war.namelist() if name.startswith('WEB-INF/lib/')}
        for artifact, version in [('spring-boot', boot), ('spring-webmvc', framework),
                                  ('spring-security-core', security), ('spring-batch-core', batch)]:
            if f'{artifact}-{version}.jar' not in libs:
                raise SystemExit(f'WAR 의존성 불일치: {artifact} {version}')
        if war.read(f'WEB-INF/lib/{jar.name}') != jar.read_bytes():
            raise SystemExit('WAR의 FDL Security가 리액터 빌드 결과와 다릅니다.')
        for name in war.namelist():
            if name.startswith('WEB-INF/classes/') and name.endswith('.class'):
                with war.open(name) as stream:
                    if int.from_bytes(stream.read(8)[6:], 'big') != 61:
                        raise SystemExit(f'Java 17 바이트코드가 아닙니다: {name}')
    print('WAR: reactor FDL Security matched, Java 17')


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('boot', choices=VERSIONS)
    boot = parser.parse_args().boot
    framework, security, junit, micrometer, tracing, batch = VERSIONS[boot]
    versions = {
        'spring-boot': boot, 'spring.boot': boot, 'spring.framework': framework,
        'spring.security': security, 'spring.integration': security, 'spring.batch': batch,
        'junit': junit, 'micrometer': micrometer, 'micrometer.egov': micrometer,
        'micrometer.tracing': tracing, 'micrometer.tracing.egov': tracing,
        # jackson.version은 Jackson 2와 3의 BOM에서 공유하므로 전역 재정의하지 않습니다.
        'jakarta.servlet': '6.1.0', 'jakarta.annotation': '3.0.0',
    }
    subprocess.run(['mvn', '-B', '-ntp', '-f', str(HERE / 'pom.xml'),
                    *(f'-D{k}.version={v}' for k, v in versions.items()),
                    '-Ptest', '-DskipTests=false', '-DfailIfNoTests=true', 'clean', 'verify'], check=True)
    verify_war(boot, framework, security, batch)
    cases = test_ids(COMMON, 1338)
    security_tests = sum(case.startswith(('egovframework.com.security.',
                          'egovframework.com.uat.uia.filter.EgovSpringSecurityLoginFilterTest#')) for case in cases)
    if security_tests < 38 or len(cases) - security_tests < 1306:
        raise SystemExit(f'공통컴포넌트 테스트 누락: 전체 {len(cases)}건 중 보안 {security_tests}건')
    print(f'Common security: {security_tests} passed (included in WAR tests)')
    for module, minimum in [(FDL, 47), (STARTER, 4), (STRING, 189), (LOGGING, 40)]:
        for path in (module / 'target/classes').rglob('*.class'):
            with path.open('rb') as stream:
                if int.from_bytes(stream.read(8)[6:], 'big') != 61:
                    raise SystemExit(f'Java 17 바이트코드가 아닙니다: {path}')
        cases.extend(test_ids(module, minimum))
    (COMMON / 'target/tests.txt').write_text(''.join(t + '\n' for t in sorted(cases)), encoding='utf-8')


if __name__ == '__main__':
    main()
