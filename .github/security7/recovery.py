"""Chrome에서 읽은 메모 ID와 쓰기 중지 후의 DB 대조 결과를 기록합니다."""
import hashlib
import json
from pathlib import Path
import sys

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
rows = (stage / 'source.counts').read_bytes()
result = {
    'db': report['db'],
    'tables': len(rows.splitlines()),
    'rows': sum(int(row.split()[-1]) for row in rows.splitlines()),
    'counts_sha256': hashlib.sha256(rows).hexdigest(),
    'memo_sha256': hashlib.sha256((stage / 'source.memo').read_bytes()).hexdigest(),
    'member_memos': counts,
    'ci_main_roles': roles,
}
(ops / 'recovery.json').write_text(json.dumps(result) + '\n')
print('Recovery:', json.dumps(result))
