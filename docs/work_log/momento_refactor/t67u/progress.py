import datetime as dt
import json
import pathlib
import statistics
import sys
p=pathlib.Path(__file__).parent
rows=[json.loads(line) for line in (p/'monitor.jsonl').read_text().splitlines() if line.strip()]
snap=[r for r in rows if r['kind']=='snapshot']
writers=[r for r in rows if r['kind']=='writer' and r['cpu'] is not None]
if not snap or not writers: sys.exit()
base=json.loads((p/'baseline.jsonl').read_text().splitlines()[0])
def elapsed(row): return (dt.datetime.fromisoformat(row['time'])-dt.datetime.fromisoformat(snap[0]['time'])).total_seconds()
a,b=snap[0],snap[-1]
rate=(a['remaining']-b['remaining'])*60/elapsed(b) if elapsed(b)>0 else None
v=sorted(r['cpu'] for r in writers)
c=[float(r['cpu'][:-1]) for r in snap]
spike=longest=0
for prev,cur in zip(writers,writers[1:]):
    spike=spike+cur['elapsed']-prev['elapsed'] if cur['cpu']>=95 else 0
    longest=max(longest,spike)
print(json.dumps(dict(time=b['time'],elapsed_min=round(elapsed(b)/60,2),first=a['remaining'],remaining=b['remaining'],delta=base['remaining']-b['remaining'],per_minute=round(rate,2) if rate else None,eta_min=round(b['remaining']/rate,1) if rate and rate>0 else None,jobs=b['jobs'],failures=[x[0] for x in b['failures']],cpu_min=min(c),cpu_median=statistics.median(c),cpu_max=max(c),writer_intervals=len(v),writer_avg=round(statistics.mean(v),2),writer_p95=v[int(.95*(len(v)-1))],writer_max=max(v),longest_above_95s=round(longest,2),disk=b['disk'])))
