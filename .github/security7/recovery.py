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

before_cleanup = ('recreated', 'preclean', 'untouched', 'retained')
after_cleanup = ('cleaned', 'postclean', 'inspected', 'stable')
after_delete = ('removed', 'recovered', 'intact') + before_cleanup
snapshots = ('edited', 'reopened', 'preserved', 'source', 'restored', 'written', 'unchanged') + after_delete + after_cleanup + ('rewound',)
memo_rounds = ('memo', 'overlap')
memo_edited = tuple(prefix + name for prefix in memo_rounds for name in ('Updated', 'Reopened', 'Kept', 'Reverted', 'Read'))
memo_deleted = tuple(prefix + name for prefix in memo_rounds for name in ('Deleted', 'Gone', 'Checked', 'Intact', 'Stable'))
snapshots += memo_edited + memo_deleted
roles = {name: (stage / f'{name}.policy').read_text().strip() for name in snapshots}
if any(value != 'ROLE_ADMIN' for value in roles.values()):
    raise SystemExit(f'복원 전후 ci-main 권한이 관리자 전용이 아닙니다: {roles}')
counts = {name: int((stage / f'{name}.total').read_text()) for name in snapshots}
if any(count != (2 if name in ('edited', 'reopened', 'preserved', 'source', 'restored', 'unchanged') + memo_deleted else 3)
       for name, count in counts.items()):
    raise SystemExit(f'복원 전후 회원 메모 개수가 다릅니다: {counts}')
# 제목과 일정이 바뀌어도 수정 대상의 ID는 유지되고, 다른 두 메모의 모든 열은 불변입니다.
survivors = {key: records[key] for key in ('previous', 'restored')}
target = records['candidate']
memo_records = {}
for prefix, version in [('memo', 'updated'), ('overlap', 'secondA')]:
    for step in ('Edit', 'Delete', 'Absent', 'Recovered'):
        phase = prefix + step
        browser = json.loads((ops / f'{phase}.json').read_text())
        expected = {**survivors, version: target} if step in ('Edit', 'Recovered') else survivors
        if browser['phase'] != phase or browser['db'] != report['db'] or browser['records'] != expected or browser['pageErrors']:
            raise SystemExit(f'{phase}: 메모 수정·삭제·복원 결과가 다릅니다.')
        memo_records[phase] = expected


def memo_rows(name):
    separator = '|' if report['db'] == 'postgres' else '\t'
    return {line.split(separator, 1)[0]: line for line in (stage / f'{name}.memo').read_text().splitlines()}


original_memos = memo_rows('rewound')
edited_memos = memo_rows('memoUpdated')
if original_memos.keys() != edited_memos.keys() or original_memos[target] == edited_memos[target]:
    raise SystemExit('메모 수정 시 대상 ID가 바뀌었거나 내용이 그대로입니다.')
deleted_memos = {key: row for key, row in original_memos.items() if key != target}
if deleted_memos != {key: row for key, row in edited_memos.items() if key != target}:
    raise SystemExit('메모 수정 중 다른 행이 달라졌습니다.')
overlap_rows = memo_rows('overlapUpdated')
if (overlap_rows.keys() != edited_memos.keys() or overlap_rows[target] == edited_memos[target]
        or any(overlap_rows[key] != row for key, row in deleted_memos.items())):
    raise SystemExit('두 창 편집 후 대상 메모 또는 다른 메모가 예상과 다릅니다.')
for name in memo_edited + memo_deleted:
    saved = overlap_rows if name.startswith('overlap') else edited_memos
    if memo_rows(name) != (saved if name in memo_edited else deleted_memos):
        raise SystemExit(f'{name}: 복원 후 메모 원문 불일치')
    for suffix in ('files', 'sha256'):
        if (stage / f'{name}.{suffix}').read_bytes() != (stage / f'written.{suffix}').read_bytes():
            raise SystemExit(f'{name}: 메모 처리 중 FAQ 첨부가 변경됐습니다.')

policies = {}
for phase in ('candidate', 'edited', 'restored', 'removed', 'recovered', 'postclean', 'fallback', 'rewound', *memo_records):
    folder = Path('target/chrome')
    if phase != 'candidate':
        folder /= phase
    policy = json.loads((folder / 'policy.json').read_text())
    if policy['phase'] != phase or policy['db'] != report['db']:
        raise SystemExit(f'{phase}: Chrome 권한 검증 대상 불일치')
    policies[phase] = policy
for phase, expected in memo_records.items():
    result = policies[phase]
    baseline = policies['restored']
    if result['memoRecords'] != expected or result['pageErrors']:
        raise SystemExit(f'{phase}: 다른 회원 로그아웃 후 작성자의 메모 조회 불일치')
    if (result['stages'] != baseline['stages'] or result['logins'] != baseline['logins']
            or result['afterLogout'] != {**baseline['afterLogout'], 'second': 'ciMemo'.ljust(20, '0')}):
        raise SystemExit(f'{phase}: 권한 재적재·원본 DB 또는 로그아웃 분리 결과 불일치')
    visibility = {step: {'writer': len(expected), 'other': 0} for step in ('before', 'granted', 'revoked')}
    if result['memoVisibility'] != visibility:
        raise SystemExit(f'{phase}: 권한 변경 중 다른 회원과 작성자의 메모 목록 불일치')
    peers = {'overlapEdit': 1, 'overlapDelete': 2}.get(phase, 0)
    if peers:
        windows = [{'stage': step, 'results': [{'access': status, 'admin': 403, 'count': len(expected)}] * peers}
                   for step, status in [('before', 403), ('granted', 200), ('revoked', 403), ('afterLogout', 403)]]
        if result['writerWindows'] != windows:
            raise SystemExit(f'{phase}: 충돌에 참여한 다른 창의 권한 또는 메모 목록 불일치')
for key in ('logins', 'afterLogout'):
    if policies['candidate'][key] != policies['restored'][key]:
        raise SystemExit(f'복귀 후 세션 검증 결과 불일치: {key}')
for current, restored in zip(policies['candidate']['stages'], policies['restored']['stages'], strict=True):
    if restored.pop('original') != ['ROLE_ADMIN'] or restored != current:
        raise SystemExit(f"복귀 후 권한 검증 결과 불일치: {current['stage']}")

# 수정 직후, 첫 복원 후 삭제 직전, 삭제 직후, 두 번째 복원 직후를 구별합니다.
created, reopened, final = (policies[k]['attachments'] for k in ('candidate', 'edited', 'restored'))
if created['updated'][:2] != created['candidate'] or created['updated'] != reopened['updated']:
    raise SystemExit('수정 전 첨부 또는 첫 복원 후 다운로드가 달라졌습니다.')
if reopened['updated'][1:] != reopened['candidate'] or reopened['candidate'] != final['candidate']:
    raise SystemExit('개별 삭제 후 남은 첨부 또는 두 번째 복원 후 다운로드가 달라졌습니다.')

edited, source, written = ((stage / f'{k}.files').read_text().splitlines() for k in ('edited', 'source', 'written'))
if len(edited) != 3 or source != edited[1:] or len(written) != 4 or written[:2] != source:
    raise SystemExit('FAQ 첨부 상세 행이 수정·삭제 또는 복귀 후 예상과 다릅니다.')
if len({tuple(row.split('|')[1:3]) for row in edited}) != 1:
    raise SystemExit('수정본이 기존 FAQ와 첨부 그룹을 공유하지 않습니다.')

# 게시글 전체 삭제는 개별 첨부 삭제와 달리 묶음만 비활성화하고 상세와 실물은 남깁니다.
deleted = policies['removed']['attachments']
recovered = policies['recovered']['attachments']
if policies['rewound']['attachments'] != final:
    raise SystemExit('게시글 삭제 전 백업에서 복구한 두 FAQ의 첨부 네 개가 다릅니다.')
if deleted != final or recovered['restored'] != final['restored']:
    raise SystemExit('게시글 삭제 전 또는 복원 후 다른 FAQ의 다운로드 결과가 다릅니다.')
inactive = {name: (stage / f'{name}.inactive').read_text().splitlines() for name in snapshots}
retained = ['|'.join(row.split('|')[2:8]) for row in source]
for name, rows in inactive.items():
    if rows != (retained if name in after_delete else []):
        raise SystemExit(f'{name}: 삭제한 FAQ의 미사용 첨부 상세 불일치')
survivor = written[2:]
recreated = (stage / 'recreated.files').read_text().splitlines()
if (stage / 'removed.files').read_text().splitlines() != survivor or len(recreated) != 4 or recreated[2:] != survivor:
    raise SystemExit('게시글 삭제·재등록 후 다른 FAQ의 첨부가 달라졌습니다.')
new_group = {tuple(row.split('|')[:3]) for row in recreated[:2]}
if len(new_group) != 1:
    raise SystemExit('재등록한 파일이 같은 FAQ와 묶음에 속하지 않습니다.')
title, faq_id, group_id = new_group.pop()
if title != '첨부 복구 candidate' or any(faq_id == r.split('|')[1] or group_id == r.split('|')[2] for r in written):
    raise SystemExit('같은 제목으로 재등록한 FAQ가 기존 글이나 첨부 묶음을 재사용했습니다.')

# 정리 작업은 미사용 묶음 한 개와 상세 두 행 외의 데이터를 바꾸면 안 됩니다.
def table_counts(name):
    rows = (stage / f'{name}.counts').read_text().splitlines()
    return {key.upper(): int(value) for key, value in (row.split() for row in rows)}


expected = table_counts('preclean')
expected['COMTNFILE'] -= 1
expected['COMTNFILEDETAIL'] -= 2
if table_counts('cleaned') != expected:
    raise SystemExit('미사용 첨부 정리 전후의 테이블별 행 수 차이가 예상과 다릅니다.')
for suffix in ('faq', 'memo', 'methods'):
    if (stage / f'preclean.{suffix}').read_bytes() != (stage / f'cleaned.{suffix}').read_bytes():
        raise SystemExit(f'미사용 첨부 정리 중 {suffix} 내용이 달라졌습니다.')
for phase in ('postclean', 'fallback'):
    if policies[phase]['attachments'] != recovered:
        raise SystemExit(f'{phase}: 정리 후 백업에서 복원한 활성 첨부 다운로드가 다릅니다.')

# 삭제 전 다운로드와 저장명을 기준으로 미사용 파일까지 빠짐없이 대조합니다.
physical = {}
for name, rows, downloads in [('edited', edited, created['updated']), ('source', source, final['candidate']),
                              ('written', written, final['candidate'] + final['restored']),
                              ('removed', survivor, final['restored']),
                              ('recreated', recreated, recovered['recreated'] + recovered['restored']),
                              ('cleaned', recreated, recovered['recreated'] + recovered['restored'])]:
    stored = {}
    for row, item in zip(inactive[name], final['candidate'] if name in after_delete else [], strict=True):
        stored[row.split('|')[3]] = item['sha256']
    for row, item in zip(rows, downloads, strict=True):
        title, row_id, _, _, folder, filename, original, size, answer = row.split('|')
        expected_answer = '복구 답변 restored'
        if title == '첨부 복구 candidate':
            expected_answer = '복구 답변 recreated' if row_id == faq_id else '첨부 변경을 반영한 답변'
        if folder != '/upload/allinone' or filename in stored or answer != expected_answer:
            raise SystemExit(f'{name}: FAQ 본문 또는 첨부 메타데이터 불일치: {original}')
        if item['name'] != original or item['size'] != int(size):
            raise SystemExit(f'{name}: FAQ 파일명 또는 크기가 다릅니다: {original}')
        stored[filename] = item['sha256']
    actual = {file: sha for sha, file in (line.split() for line in (stage / f'{name}.sha256').read_text().splitlines())}
    if stored != actual:
        raise SystemExit(f'{name}: FAQ 저장 파일과 다운로드 결과가 다릅니다.')
    physical[name] = len(actual)
for name in after_cleanup:
    if (stage / f'{name}.files').read_text().splitlines() != recreated:
        raise SystemExit(f'{name}: 정리 후 활성 첨부 메타데이터가 변경됐습니다.')
    if (stage / f'{name}.sha256').read_bytes() != (stage / 'cleaned.sha256').read_bytes():
        raise SystemExit(f'{name}: 정리 후 저장 파일이 변경됐습니다.')
for name in snapshots:
    if name not in physical:
        physical[name] = len((stage / f'{name}.sha256').read_text().splitlines())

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
    'memo_rows_sha256': {name: digest(stage / f'{name}.memo') for name in snapshots},
    'attachment_counts': {name: len((stage / f'{name}.files').read_text().splitlines()) for name in snapshots},
    'attachment_metadata_sha256': digest(stage / 'source.files'),
    'edited_metadata_sha256': digest(stage / 'edited.files'),
    'stored_file_counts': physical,
    'storage_sha256': {name: digest(stage / f'{name}.sha256') for name in snapshots},
    'active_metadata_sha256': {name: digest(stage / f'{name}.files') for name in snapshots},
    'inactive_attachment_counts': {name: len(rows) for name, rows in inactive.items()},
    'inactive_metadata_sha256': digest(stage / 'removed.inactive'),
    'faq_rows_sha256': {name: digest(stage / f'{name}.faq') for name in snapshots},
    'retained_files': {item['name']: item['sha256'] for item in final['candidate']},
    'faq_ids': {'deleted': source[0].split('|')[1], 'recreated': faq_id},
    'attachment_group_ids': {'deleted': source[0].split('|')[2], 'recreated': group_id},
    'deleted_file_sha256': created['candidate'][0]['sha256'],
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
