#!/usr/bin/env python3
"""分库切片漂移校验（打磨8）：云版各服务手写的 db/migration/<域>/V1__init_*.sql 切片，
必须与单体版 PG 基线（mugsun-boot-core 的 V1__baseline_0_2.sql）在「表与列定义」层面一致。

历史上切片是第二份手写副本，只靠人肉同步对齐（第二轮修过 sys_sms 三列、
ai_dataset_table.tenant_id 两处漂移）。本脚本按 CREATE TABLE 块归一化比对：
列名集合 + 每列的类型/约束归一文本；块外内容（索引/注释/种子）不比。
用法： python3 scripts/check_split_db_slices.py [--boot ../mugsun-boot] [--cloud .]
漂移时退出码 1 并逐项打印；全对退出码 0。
"""
import argparse
import re
import sys
from pathlib import Path

CREATE_RE = re.compile(r'CREATE\s+TABLE\s+(?:IF\s+NOT\s+EXISTS\s+)?"?([A-Za-z0-9_]+)"?\s*\(', re.I)
SKIP_PREFIXES = ('primary key', 'unique', 'key ', 'index ', 'constraint', 'foreign key', 'check', 'like ')


def normalize(text: str) -> str:
    text = re.sub(r'--[^\n]*', '', text)
    return re.sub(r'\s+', ' ', text).strip().lower().rstrip(',').strip()


def split_top_level(body: str):
    parts, depth, cur = [], 0, ''
    in_str = False
    i = 0
    while i < len(body):
        ch = body[i]
        if in_str:
            cur += ch
            if ch == "'":
                in_str = False
        elif ch == "'":
            in_str = True
            cur += ch
        elif ch == '(':
            depth += 1
            cur += ch
        elif ch == ')':
            depth -= 1
            cur += ch
        elif ch == ',' and depth == 0:
            parts.append(cur)
            cur = ''
        else:
            cur += ch
        i += 1
    if cur.strip():
        parts.append(cur)
    return parts


def parse_tables(sql: str) -> dict:
    """返回 {表名: {列名: 归一定义}}；表级约束行记在特殊键 __constraints__ 里单独比对。"""
    sql = re.sub(r'/\*.*?\*/', '', sql, flags=re.S)
    tables = {}
    for m in CREATE_RE.finditer(sql):
        name = m.group(1).lower()
        start = m.end()
        depth = 1
        i = start
        in_str = False
        while i < len(sql) and depth > 0:
            ch = sql[i]
            if in_str:
                if ch == "'":
                    in_str = False
            elif ch == "'":
                in_str = True
            elif ch == '(':
                depth += 1
            elif ch == ')':
                depth -= 1
            i += 1
        body = sql[start:i - 1]
        cols = {}
        constraints = []
        for item in split_top_level(body):
            norm = normalize(item)
            if not norm:
                continue
            head = norm.split(' ', 1)[0].strip('"')
            if norm.startswith(SKIP_PREFIXES):
                constraints.append(norm)
            else:
                cols[head.strip('"')] = norm
        if constraints:
            cols['__constraints__'] = ' | '.join(sorted(constraints))
        if name in tables:
            # 同表多段 CREATE（理论上不该有）合并并标记
            tables[name].update(cols)
        else:
            tables[name] = cols
    return tables


def main() -> int:
    ap = argparse.ArgumentParser()
    here = Path(__file__).resolve()
    ap.add_argument('--cloud', default=str(here.parent.parent))
    ap.add_argument('--boot', default=str(here.parent.parent.parent / 'mugsun-boot'))
    args = ap.parse_args()
    cloud = Path(args.cloud)
    boot = Path(args.boot)

    baseline_path = boot / 'mugsun-boot-core/src/main/resources/db/migration/V1__baseline_0_2.sql'
    if not baseline_path.exists():
        print(f'找不到单体 PG 基线：{baseline_path}', file=sys.stderr)
        return 2
    baseline = parse_tables(baseline_path.read_text(encoding='utf-8', errors='replace'))

    problems = []

    # 云版 system 内置的 boot 基线副本应与单体版逐字一致（同步漏跑会在这里现形）
    cloud_copy = cloud / 'mugsun-cloud-service/mugsun-cloud-system/src/boot/resources/db/migration/V1__baseline_0_2.sql'
    if cloud_copy.exists():
        if cloud_copy.read_bytes() != baseline_path.read_bytes():
            problems.append('cloud-system 内置基线副本与 mugsun-boot 基线不一致（sync_from_boot 未跑或跑了一半）')

    slices = sorted(cloud.glob('**/db/migration/*/V1__init_*.sql'))
    slices = [s for s in slices if 'target' not in s.parts]
    checked_tables = 0
    for slice_path in slices:
        tables = parse_tables(slice_path.read_text(encoding='utf-8', errors='replace'))
        rel = slice_path.relative_to(cloud)
        for tname, cols in tables.items():
            checked_tables += 1
            base = baseline.get(tname)
            if base is None:
                problems.append(f'{rel}: 表 {tname} 不在单体基线里（凭空多出来的表？）')
                continue
            for col in sorted(set(base) | set(cols)):
                if col not in cols:
                    problems.append(f'{rel}: {tname}.{col} 单体基线有、切片缺')
                elif col not in base:
                    problems.append(f'{rel}: {tname}.{col} 切片有、单体基线没有')
                elif base[col] != cols[col]:
                    problems.append(f'{rel}: {tname}.{col} 定义漂移\n    基线: {base[col]}\n    切片: {cols[col]}')

    print(f'基线表数={len(baseline)} 切片文件={len(slices)} 切片表定义校验数={checked_tables}')
    if problems:
        print(f'\n发现 {len(problems)} 处漂移：')
        for p in problems:
            print(' -', p)
        return 1
    print('全部切片与单体基线在表/列层面一致。')
    return 0


if __name__ == '__main__':
    sys.exit(main())
