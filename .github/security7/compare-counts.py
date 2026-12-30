"""FAQ 수정·삭제 시점별 테이블 행 수와 복원본·원본의 로그 집계를 대조합니다."""
import hashlib
import json
from pathlib import Path


def read_counts(path, separator):
    counts = {}
    for line in path.read_text().splitlines():
        key, value = line.rsplit(separator, 1)
        if key in counts:
            raise SystemExit(f'{path}: 중복 집계 {key}')
        counts[key] = int(value)
    return counts


def compare():
    ops = Path('target/ops')
    report = json.loads((ops / 'recovery.json').read_text())
    folder = ops / 'counts'
    db = report['db']
    totals = {}
    logs = {}
    # 개별 삭제와 달리 게시글 전체 삭제는 첨부 묶음만 미사용으로 바꾸며 상세를 남깁니다.
    expected_rows = {
        'edited': (1, 1, 3),
        'source': (1, 1, 2),
        'written': (2, 2, 4),
        'removed': (1, 2, 4),
        'recreated': (2, 3, 6),
    }
    for phase, expected in expected_rows.items():
        raw = folder / f'{phase}.counts'
        rows = {name.upper(): n for name, n in read_counts(raw, ' ').items()}
        methods = read_counts(folder / f'{phase}.methods', '|')
        if len(rows) != 183 or sum(methods.values()) != rows['COMTNSYSLOG']:
            raise SystemExit(f'{db}/{phase}: 테이블 또는 메서드 집계 누락')
        actual = (rows['COMTNFAQINFO'], rows['COMTNFILE'], rows['COMTNFILEDETAIL'])
        if actual != expected:
            raise SystemExit(f'{db}/{phase}: FAQ·첨부 묶음·상세 {actual} != {expected}')
        totals[phase] = sum(rows.values())
        logs[phase] = methods
    for before, after, calls in [
        ('written', 'removed', ('deleteFaq', 'deleteAllFileInf')),
        ('removed', 'recreated', ('insertFaq', 'insertFileInfs')),
    ]:
        for method in calls:
            if logs[after].get(method, 0) - logs[before].get(method, 0) != 1:
                raise SystemExit(f'{db}/{after}: {method} 호출 수 불일치')
    for phase in ('removed', 'recovered', 'intact', 'recreated'):
        active = report['attachment_counts'][phase]
        inactive = report['inactive_attachment_counts'][phase]
        physical = report['stored_file_counts'][phase]
        expected = expected_rows['recreated' if phase == 'recreated' else 'removed'][2]
        if inactive != 2 or active + inactive != expected or physical != expected:
            raise SystemExit(f'{db}/{phase}: 활성 {active}, 미사용 {inactive}, 저장 {physical}개')
    for original, copies in [
        ('edited', ('reopened', 'preserved')),
        ('source', ('restored', 'unchanged')),
        ('written', ('rewound',)),
        ('removed', ('recovered', 'intact')),
    ]:
        for suffix in ('counts', 'methods'):
            data = (folder / f'{original}.{suffix}').read_bytes()
            for copy in copies:
                if (folder / f'{copy}.{suffix}').read_bytes() != data:
                    raise SystemExit(f'{db}: {original}와 {copy}의 {suffix} 불일치')
    source = (folder / 'source.counts').read_bytes()
    if hashlib.sha256(source).hexdigest() != report['counts_sha256'] or totals['source'] != report['rows']:
        raise SystemExit(f'{db}: 복원 보고서와 삭제 후 DB 집계 불일치')
    print('FAQ snapshots:', db, totals)


if __name__ == '__main__':
    compare()
