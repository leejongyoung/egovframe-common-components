"""쓰기 중지 시점의 테이블별 전체 행을 순서와 무관하게 비교합니다."""
from hashlib import sha256
from pathlib import Path
import re
import subprocess
import sys


def query(sql):
    return subprocess.run(client, input=sql, text=True, check=True, stdout=subprocess.PIPE).stdout.splitlines()


def expressions(tables):
    if db == 'postgres':
        # record_send에 열 경계, NULL 여부와 bytea 원문이 포함됩니다.
        return {table: "encode(sha256(record_send(t)), 'hex')" for table in tables}
    columns = {table: [] for table in tables}
    for line in query("""
            SELECT CONCAT(TABLE_NAME, ' ', COLUMN_NAME) FROM information_schema.columns
            WHERE TABLE_SCHEMA = DATABASE() ORDER BY TABLE_NAME, ORDINAL_POSITION;
            """):
        table, field = line.split()
        if table in columns:
            # 숫자도 문자열로 변환한 뒤 해시합니다. NULL은 빈 문자열과 구별합니다.
            quoted = field.replace('`', '``')
            columns[table].append(f"IFNULL(SHA2(CAST(t.`{quoted}` AS BINARY), 256), '-')")
    return {table: f"SHA2(CONCAT_WS('|', {', '.join(fields)}), 256)" for table, fields in columns.items()}


db, counts, *client = sys.argv[1:]
sizes = dict(line.split() for line in Path(counts).read_text().splitlines())
if len(sizes) != 183 or not all(re.fullmatch(r'[A-Za-z0-9_]+', name) for name in sizes):
    raise SystemExit(f'{db}: 잘못된 테이블 목록')
rows = {table: [] for table in sizes}
sql = '\n'.join(f"SELECT CONCAT('{table} ', {expr}) FROM {table} t;" for table, expr in expressions(sizes).items())
for line in query(sql):
    table, digest = line.split()
    if not re.fullmatch('[0-9a-f]{64}', digest):
        raise SystemExit(f'{db}/{table}: 행 해시를 계산하지 못했습니다.')
    rows[table].append(bytes.fromhex(digest))
for table, values in rows.items():
    if len(values) != int(sizes[table]):
        raise SystemExit(f'{db}/{table}: 행 개수와 해시 수 불일치')
    # 같은 내용의 중복 행을 유지합니다. 원문이나 행 단위 해시는 내보내지 않습니다.
    values.sort()
    print(table, sha256(b''.join(values)).hexdigest())
