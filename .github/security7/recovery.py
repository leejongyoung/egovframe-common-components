"""Chrome에서 읽은 메모 ID와 쓰기 중지 후의 DB 대조 결과를 기록합니다."""
import hashlib
import json
import os
from pathlib import Path
import sys
from zipfile import ZipFile

from verify import COMMON, test_ids


def digest(path):
    with path.open('rb') as stream:
        return hashlib.file_digest(stream, 'sha256').hexdigest()


def deployed_libs(war, root):
    with ZipFile(war) as archive:
        libs = {}
        for entry in archive.infolist():
            if not entry.filename.startswith('WEB-INF/lib/') or entry.is_dir():
                continue
            if entry.filename in libs:
                raise SystemExit(f'{war.name}: 중복 라이브러리 {entry.filename}')
            with archive.open(entry) as stream:
                libs[entry.filename] = hashlib.file_digest(stream, 'sha256').hexdigest()
    deployed = {p.relative_to(root).as_posix(): digest(p)
                for p in (root / 'WEB-INF/lib').rglob('*') if p.is_file()}
    if deployed != libs:
        raise SystemExit(f'{war.name}: WAR와 Tomcat 배포본의 라이브러리가 다릅니다.')
    return libs

stage = Path(sys.argv[1])
ops = Path('target/ops')
records = {}
for phase in ('previous', 'candidate', 'restored'):
    report = json.loads((ops / f'{phase}.json').read_text())
    current = report['records']
    if not records.items() <= current.items() or current.keys() != records.keys() | {phase}:
        raise SystemExit(f'{phase}: 이전 메모의 ID가 바뀌었습니다.')
    records = current

snapshots = ('source', 'restored', 'written', 'unchanged')
roles = {name: (stage / f'{name}.policy').read_text().strip() for name in snapshots}
if any(value != 'ROLE_ADMIN' for value in roles.values()):
    raise SystemExit(f'복원 전후 ci-main 권한이 관리자 전용이 아닙니다: {roles}')
counts = {name: int((stage / f'{name}.total').read_text()) for name in snapshots}
if counts != {'source': 2, 'restored': 2, 'written': 3, 'unchanged': 2}:
    raise SystemExit(f'복원 전후 회원 메모 개수가 다릅니다: {counts}')
policies = {}
for phase, folder in [('candidate', Path('target/chrome')), ('restored', Path('target/chrome/restored'))]:
    policy = json.loads((folder / 'policy.json').read_text())
    if policy['phase'] != phase or policy['db'] != report['db']:
        raise SystemExit(f'{phase}: Chrome 권한 검증 대상 불일치')
    policies[phase] = policy
for key in ('logins', 'afterLogout'):
    if policies['candidate'][key] != policies['restored'][key]:
        raise SystemExit(f'복귀 후 세션 검증 결과 불일치: {key}')
for current, restored in zip(policies['candidate']['stages'], policies['restored']['stages'], strict=True):
    if restored.pop('original') != ['ROLE_ADMIN'] or restored != current:
        raise SystemExit(f"복귀 후 권한 검증 결과 불일치: {current['stage']}")

previous = Path(os.environ['PREVIOUS_WAR'])
rollback = Path(os.environ['ROLLBACK_WAR'])
stock = deployed_libs(previous, stage / 'previous')
packaged = deployed_libs(rollback, stage / 'restored')
module = COMMON.parent / 'rollback-runtime/Foundation/org.egovframe.rte.fdl.security'
jar = module / 'target/egovframe-rte-fdl-security-5.1.0.jar'
fdl = f'WEB-INF/lib/{jar.name}'
if stock.keys() != packaged.keys() or {k for k in stock if stock[k] != packaged[k]} != {fdl}:
    raise SystemExit('전환 전 WAR와 복귀 WAR의 라이브러리 차이는 FDL Security 하나여야 합니다.')
if packaged[fdl] != digest(jar):
    raise SystemExit('복귀 WAR에 리액터에서 빌드한 FDL Security가 포함되지 않았습니다.')
cases = test_ids(module, 43)
if not any(case.endswith('SecuredObjectServiceImplTest#interleavedRowsKeepBothRolesAtTheFirstUrl') for case in cases):
    raise SystemExit('복귀용 FDL의 비연속 권한 회귀 검사가 누락됐습니다.')
Path('target/rollback-tests.txt').write_text(''.join(t + '\n' for t in sorted(cases)), encoding='utf-8')
rows = (stage / 'source.counts').read_bytes()
result = {
    'db': report['db'],
    'tables': len(rows.splitlines()),
    'rows': sum(int(row.split()[-1]) for row in rows.splitlines()),
    'counts_sha256': hashlib.sha256(rows).hexdigest(),
    'memo_sha256': hashlib.sha256((stage / 'source.memo').read_bytes()).hexdigest(),
    'member_memos': counts,
    'ci_main_roles': roles,
    'policy_phases': list(policies),
    'previous_war_sha256': digest(previous),
    'rollback_war_sha256': digest(rollback),
    'verified_libraries': len(packaged),
    'previous_fdl_sha256': stock[fdl],
    'rollback_fdl': 'packaged',
    'rollback_fdl_sha256': packaged[fdl],
}
(ops / 'recovery.json').write_text(json.dumps(result) + '\n')
print('Recovery:', json.dumps(result))
