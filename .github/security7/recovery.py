"""Chrome에서 읽은 메모 ID와 쓰기 중지 후의 DB 대조 결과를 기록합니다."""
import hashlib
import json
import os
from pathlib import Path
import sys

stage = Path(sys.argv[1])
ops = Path('target/ops')
# PR #1420 (5319302f6d)의 두 파일만 고정해 실제 배포된 양쪽 JSP를 확인합니다.
jsp_hashes = {}
for path, expected in {
    'cmm/EgovUnitContent.jsp': '67aa9c5c37e7d8ec67f9b997a1160e87855069d217417e6d3029cef3f061793f',
    'uat/uia/EgovLoginUsr.jsp': 'd1d9a587873703059c312537967ce759c0983966e8a6a4db3f2cc3f09da7d44e',
}.items():
    for deployment in ('ROOT', 'previous'):
        jsp = stage / deployment / 'WEB-INF/jsp/egovframework/com' / path
        actual = hashlib.sha256(jsp.read_bytes()).hexdigest()
        if actual != expected:
            raise SystemExit(f'{deployment}: PR #1420과 JSP가 다릅니다: {path}')
    jsp_hashes[path] = actual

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
fdl = stage / 'previous/WEB-INF/lib/egovframe-rte-fdl-security-5.1.0.jar'
if os.environ.get('ROLLBACK_FDL'):
    from verify import test_ids

    module = Path(os.environ['ROLLBACK_FDL']).resolve().parents[1]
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
    'rollback_fdl': 'corrected' if os.environ.get('ROLLBACK_FDL') else 'stock',
    'rollback_fdl_sha256': hashlib.sha256(fdl.read_bytes()).hexdigest(),
    'jsp_sha256': jsp_hashes,
}
(ops / 'recovery.json').write_text(json.dumps(result) + '\n')
print('Recovery:', json.dumps(result))
