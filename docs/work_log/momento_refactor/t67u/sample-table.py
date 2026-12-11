from pathlib import Path
import json
p=Path(__file__).parent
rows=[json.loads(line) for line in (p/'samples.jsonl').read_text().splitlines()]
print('| Media ID | Original format | Original bytes | Preview bytes | Original W×H | JPEG W×H | Change |')
print('|---:|---|---:|---:|---|---|---:|')
for row in rows:
    if row['kind'] != 'sample': continue
    _,ow,oh=row['original'].split()
    _,pw,ph=row['preview'].split()
    a,b=row['original_bytes'],row['preview_bytes']
    print(f"| {row['media_id']} | {row['mime']} | {a:,} | {b:,} | {ow}×{oh} | {pw}×{ph} | {(b/a-1)*100:+.1f}% |")
