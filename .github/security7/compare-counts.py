"""FAQ 수정·삭제·정리 시점별 테이블 내용과 복원본·원본의 로그 집계를 대조합니다."""
import hashlib
import json
from pathlib import Path


def read_values(path, separator, convert=int):
    counts = {}
    for line in path.read_text().splitlines():
        key, value = line.rsplit(separator, 1)
        if key in counts:
            raise SystemExit(f'{path}: 중복 집계 {key}')
        counts[key] = convert(value)
    return counts


def compare():
    ops = Path('target/ops')
    report = json.loads((ops / 'recovery.json').read_text())
    folder = ops / 'counts'
    db = report['db']
    totals = {}
    logs = {}
    rows_by_phase = {}
    hashes = {}
    # 개별 삭제와 달리 게시글 전체 삭제는 첨부 묶음만 미사용으로 바꾸며 상세를 남깁니다.
    expected_rows = {
        'edited': (1, 1, 3),
        'source': (1, 1, 2),
        'written': (2, 2, 4),
        'removed': (1, 2, 4),
        'recreated': (2, 3, 6),
        'cleaned': (2, 2, 4),
        'inspected': (2, 2, 4),
    }
    for prefix in ('memo', 'overlap'):
        for suffix in ('Updated', 'Deleted', 'Checked', 'Read'):
            expected_rows[prefix + suffix] = (2, 2, 4)
    for phase, expected in expected_rows.items():
        raw = folder / f'{phase}.counts'
        rows = {name.upper(): n for name, n in read_values(raw, ' ').items()}
        methods = read_values(folder / f'{phase}.methods', '|')
        digests = {name.upper(): v for name, v in read_values(folder / f'{phase}.rows', ' ', str).items()}
        if len(rows) != 183 or digests.keys() != rows.keys() or sum(methods.values()) != rows['COMTNSYSLOG']:
            raise SystemExit(f'{db}/{phase}: 테이블 또는 메서드 집계 누락')
        actual = (rows['COMTNFAQINFO'], rows['COMTNFILE'], rows['COMTNFILEDETAIL'])
        if actual != expected:
            raise SystemExit(f'{db}/{phase}: FAQ·첨부 묶음·상세 {actual} != {expected}')
        rows_by_phase[phase] = rows
        hashes[phase] = digests
        totals[phase] = sum(rows.values())
        logs[phase] = methods
    for before, after, calls in [
        ('written', 'removed', ('deleteFaq', 'deleteAllFileInf')),
        ('removed', 'recreated', ('insertFaq', 'insertFileInfs')),
        ('written', 'memoUpdated', ('updateMemoTodo',)),
        ('memoUpdated', 'memoDeleted', ('deleteMemoTodo',)),
    ]:
        for method in calls:
            if logs[after].get(method, 0) - logs[before].get(method, 0) != 1:
                raise SystemExit(f'{db}/{after}: {method} 호출 수 불일치')
    copies = {
        'edited': ('reopened', 'preserved'),
        'source': ('restored', 'unchanged'),
        'written': ('rewound',),
        'removed': ('recovered', 'intact'),
        'recreated': ('preclean', 'untouched', 'retained'),
        'cleaned': ('postclean', 'stable'),
    }
    for prefix in ('memo', 'overlap'):
        copies[prefix + 'Updated'] = (prefix + 'Reopened', prefix + 'Kept', prefix + 'Reverted')
        copies[prefix + 'Deleted'] = (prefix + 'Gone', prefix + 'Intact')
        copies[prefix + 'Checked'] = (prefix + 'Stable',)
    for before, after, changes in [
        # 충돌한 수정 세 번과 삭제 한 번도 서비스 호출입니다. 실제 저장은 네 번입니다.
        ('memoRead', 'overlapUpdated', (7, 1, 2)),
        ('overlapUpdated', 'overlapDeleted', (0, 1, 2)),
        ('overlapDeleted', 'overlapChecked', (0, 0, 2)),
        ('overlapUpdated', 'overlapRead', (0, 0, 2)),
    ]:
        actual = tuple(logs[after].get(method, 0) - logs[before].get(method, 0)
                       for method in ('updateMemoTodo', 'deleteMemoTodo', 'updateAuthorRoleList'))
        if actual != changes or logs[after].get('insertMemoTodo') != logs[before].get('insertMemoTodo'):
            raise SystemExit(f'{db}/{after}: 메모 수정·삭제 또는 권한 변경 횟수가 다릅니다: {actual}')
    for original, (_, _, expected) in expected_rows.items():
        unused = 2 if original in ('removed', 'recreated') else 0
        for phase in (original, *copies.get(original, ())):
            active = report['attachment_counts'][phase]
            inactive = report['inactive_attachment_counts'][phase]
            physical = report['stored_file_counts'][phase]
            if inactive != unused or active + inactive != expected or physical != expected:
                raise SystemExit(f'{db}/{phase}: 활성 {active}, 미사용 {inactive}, 저장 {physical}개')
        for suffix in ('counts', 'methods', 'rows'):
            data = (folder / f'{original}.{suffix}').read_bytes()
            for copy in copies.get(original, ()):
                if (folder / f'{copy}.{suffix}').read_bytes() != data:
                    raise SystemExit(f'{db}: {original}와 {copy}의 {suffix} 불일치')
    # preclean은 recreated의 독립 복원본입니다. 정리는 미사용 묶음과 상세만 지워야 합니다.
    removed = {'COMTNFILE': 1, 'COMTNFILEDETAIL': 2}
    for name, before in rows_by_phase['recreated'].items():
        delta = before - rows_by_phase['cleaned'][name]
        changed = hashes['recreated'][name] != hashes['cleaned'][name]
        if delta != removed.get(name, 0) or changed != (name in removed):
            raise SystemExit(f'{db}/{name}: 미사용 첨부 정리 전후 행 수 또는 내용 불일치')
    if rows_by_phase['inspected']['COMTNSYSLOG'] <= rows_by_phase['cleaned']['COMTNSYSLOG']:
        raise SystemExit(f'{db}: 정리 후 복원본에서 조회 로그가 늘지 않았습니다.')
    source = (folder / 'source.counts').read_bytes()
    if hashlib.sha256(source).hexdigest() != report['counts_sha256'] or totals['source'] != report['rows']:
        raise SystemExit(f'{db}: 복원 보고서와 삭제 후 DB 집계 불일치')
    print('FAQ snapshots:', db, totals)


if __name__ == '__main__':
    compare()
