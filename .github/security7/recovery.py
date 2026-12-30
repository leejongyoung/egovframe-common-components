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


# 공통컴포넌트 PR #1420 (5319302f6d)의 두 JSP를 원문 기준으로 확인합니다.
JSPS = {
    'WEB-INF/jsp/egovframework/com/cmm/EgovUnitContent.jsp': '67aa9c5c37e7d8ec67f9b997a1160e87855069d217417e6d3029cef3f061793f',
    'WEB-INF/jsp/egovframework/com/uat/uia/EgovLoginUsr.jsp': 'd1d9a587873703059c312537967ce759c0983966e8a6a4db3f2cc3f09da7d44e',
}


def verify_spring6(war, root):
    entries = {}
    with ZipFile(war) as archive:
        for entry in archive.infolist():
            if entry.is_dir():
                continue
            if entry.filename in entries:
                raise SystemExit(f'{war.name}: 중복 파일 {entry.filename}')
            with archive.open(entry) as stream:
                entries[entry.filename] = hashlib.file_digest(stream, 'sha256').hexdigest()
    for path, expected in JSPS.items():
        if entries.get(path) != expected or digest(root / path) != expected:
            raise SystemExit(f'{war.name}: 내장 또는 배포 JSP가 PR #1420과 다릅니다: {path}')
    deployed = {p.relative_to(root).as_posix(): digest(p)
                for p in (root / 'WEB-INF/lib').rglob('*') if p.is_file()}
    if deployed != {k: v for k, v in entries.items() if k.startswith('WEB-INF/lib/')}:
        raise SystemExit(f'{war.name}: WAR와 Tomcat 배포본의 라이브러리가 다릅니다.')
    return entries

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

# Chrome이 받은 파일명·크기·해시를 DB의 저장명과 실제 파일에 연결합니다.
downloads = policies['restored']['attachments']
if policies['candidate']['attachments'] != {'candidate': downloads['candidate']}:
    raise SystemExit('복원 후 기존 FAQ 첨부파일이 달라졌습니다.')
source = (stage / 'source.files').read_text().splitlines()
written = (stage / 'written.files').read_text().splitlines()
if len(source) != 2 or len(written) != 4 or written[:2] != source:
    raise SystemExit('복귀 후 FAQ 첨부파일 메타데이터가 다릅니다.')
for name, rows in [('source', source), ('written', written)]:
    stored = {}
    for row in rows:
        title, _, _, _, folder, filename, original, size = row.split('|')
        key = title.removeprefix('첨부 복구 ')
        match = [item for item in downloads[key] if item['name'] == original and item['size'] == int(size)]
        if folder != '/upload/allinone' or filename in stored or len(match) != 1:
            raise SystemExit(f'{name}: FAQ 파일 메타데이터 불일치: {original}')
        stored[filename] = match[0]['sha256']
    actual = {file: sha for sha, file in (line.split() for line in (stage / f'{name}.sha256').read_text().splitlines())}
    if stored != actual:
        raise SystemExit(f'{name}: FAQ 저장 파일과 다운로드 결과가 다릅니다.')

previous = Path(os.environ['PREVIOUS_WAR'])
rollback = Path(os.environ['ROLLBACK_WAR'])
for path, expected in JSPS.items():
    if digest(stage / 'ROOT' / path) != expected:
        raise SystemExit(f'최신 배포본의 JSP가 PR #1420과 다릅니다: {path}')
stock = verify_spring6(previous, stage / 'previous')
packaged = verify_spring6(rollback, stage / 'restored')
module = COMMON.parent / 'rollback-runtime/Foundation/org.egovframe.rte.fdl.security'
jar = module / 'target/egovframe-rte-fdl-security-5.1.0.jar'
fdl = f'WEB-INF/lib/{jar.name}'
if stock.keys() != packaged.keys():
    raise SystemExit(f'두 WAR의 파일 목록이 다릅니다: {stock.keys() ^ packaged.keys()}')
changed = [k for k in stock if stock[k] != packaged[k]]
if changed != [fdl]:
    raise SystemExit(f'두 WAR의 파일 차이는 FDL Security 하나여야 합니다: {changed}')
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
    'attachment_counts': {name: len((stage / f'{name}.files').read_text().splitlines()) for name in snapshots},
    'attachment_metadata_sha256': digest(stage / 'source.files'),
    'ci_main_roles': roles,
    'policy_phases': list(policies),
    'previous_war_sha256': digest(previous),
    'rollback_war_sha256': digest(rollback),
    'verified_libraries': sum(k.startswith('WEB-INF/lib/') for k in packaged),
    'verified_war_files': len(packaged),
    'changed_war_files': changed,
    'jsp_sha256': {path: packaged[path] for path in JSPS},
    'previous_fdl_sha256': stock[fdl],
    'rollback_fdl': 'packaged',
    'rollback_fdl_sha256': packaged[fdl],
}
(ops / 'recovery.json').write_text(json.dumps(result) + '\n')
print('Recovery:', json.dumps(result))
