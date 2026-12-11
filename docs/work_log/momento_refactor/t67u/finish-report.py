import datetime as dt
import json
import pathlib
import statistics
import subprocess

p = pathlib.Path(__file__).parent
report = p.parent/'IMPLEMENTATION_T67U.md'
base = json.loads((p/'baseline.jsonl').read_text().splitlines()[0])
obs = [json.loads(l) for l in (p/'monitor.jsonl').read_text().splitlines()]
snaps = [r for r in obs if r['kind']=='snapshot']
wr = [r for r in obs if r['kind']=='writer']
first,last = snaps[0],snaps[-1]
summary = json.loads((p/'progress-summary.json').read_text())
logs = json.loads((p/'logs-final.json').read_text())
samples = [json.loads(l) for l in (p/'samples.jsonl').read_text().splitlines()]
digests = dict(l.split() for l in (p/'hub-tags.txt').read_text().splitlines())
tag = (p/'tag.txt').read_text().strip()
def local(r):
    return dt.datetime.fromisoformat(r['time']).strftime('%H:%M:%S')
def format_int(n):
    return f'{n:,}'
assert len(snaps)==31 and len(wr)==901 and wr[-1]['elapsed']>=1799
assert logs['startup']==1 and logs['error']==0 and logs['database_timeout']==0
assert summary['failures']==[f[0] for f in base['failures']]
assert digests[tag]==digests['latest']
head = report.read_text().split('## Production backfill')[0].replace('The rollout observation is in progress.','Both Docker Hub release tags were published after the 30-minute production observation.')
out = []
def add(line=''):
    out.append(line)
add('## Production backfill')
add()
add(f"The read-only baseline at {local(base)} EST found {base['remaining']:,} eligible images, {base['jobs']['completed']:,} completed metadata jobs, and {base['jobs']['failed']} failed jobs. No jobs were queued or processing. The container used {base['cpu']} CPU. Its memory usage was {base['memory']}.")
add()
add('Each count uses the eligibility query in design section 4.4. A job leaves that count on requeue, before publication. The final published-file count below uses the original baseline IDs.')
add()
add('| Time (EST) | Eligible remaining | Queued | Processing | Failed | Container CPU |')
add('|---|---:|---:|---:|---:|---:|')
for r in [base,*snaps[::5]]:
    add(f"| {local(r)} | {r['remaining']:,} | {r['jobs'].get('queued',0)} | {r['jobs'].get('processing',0)} | {r['jobs'].get('failed',0)} | {r['cpu']} |")
add()
eta=dt.datetime.fromisoformat(last['time'])+dt.timedelta(minutes=summary['eta_min'])
add(f"Across the 30-minute window, the eligible count fell from {first['remaining']:,} to {last['remaining']:,}. This averages {summary['per_minute']:.1f} items per minute. At that rate, the remaining work would take about {summary['eta_min']:.0f} minutes, until approximately {eta:%H:%M} EST. File mix and concurrent imports can change that estimate.")
add()
add(f"The read-only file check at {local(samples[0])} found {samples[0]['baseline_ids_with_preview']:,} baseline candidates with a published preview path. The final metadata job counts were "+', '.join(f"{n:,} {state}" for state,n in last['jobs'].items())+".")
add()
add(f"The application emitted {len(logs['progress'])} progress messages through the final log check. The last message was `{logs['progress'][-1]}`. The two baseline failures were media IDs 14994 and 15915, both with unsupported decoder input. No new failed jobs appeared in the samples. The container logs recorded zero ERROR, DatabaseTimeout, metadata-processing failures, or backfill warnings.")
add()
add(f"The container CPU snapshots ranged from {summary['cpu_min']:.2f}% to {summary['cpu_max']:.2f}%, with a median of {summary['cpu_median']:.2f}%. Docker reports 100% for one fully used core. The SQLite writer was PID {wr[0]['pid']}, TID {wr[0]['tid']}. Its average was {summary['writer_avg']:.2f}% of one core, its 95th percentile was {summary['writer_p95']:.2f}%, and its two-second peak was {summary['writer_max']:.2f}%. The longest continuous period at or above 95% was {summary['longest_above_95s']:.1f} seconds. The monitor recorded {len(wr)-1} intervals over {wr[-1]['elapsed']:.0f} seconds.")
add()
add(f"Disk space before and after, from `df -h /data`, was `{base['disk']}` and `{last['disk']}`. The displayed precision is one TiB. The 31 status samples and 901 writer tick readings are in `t67u/monitor.jsonl`.")
add()
add('## Published preview samples')
add()
add('An anonymous preview request returned HTTP 401. Production verification therefore used the read-only database and ImageMagick inside the NAS container. Each original had a null preview path at baseline. Every sampled output was JPEG quality 90 with baseline encoding and the same dimensions as its original.')
add()
add((p/'sample-sizes.md').read_text().strip())
add()
add('## Registry and final state')
add()
add(f"The dated tag and latest both resolved to `{digests[tag]}` on Docker Hub. The final public health check repeated the two HTML, two JSON authentication, and signed APK checks. All passed. Rollback was unnecessary.")
add()
add('| Retained Docker Hub tag | Verified digest |')
add('|---|---|')
for t,d in digests.items():
    add(f'| {t} | `{d}` |')
add()
add('| Host | Local Momento tag | Image ID |')
add('|---|---|---|')
for host in ('arch','nas'):
    for line in (p/(host+'-final.txt')).read_text().splitlines():
        t,image=line.split()
        add(f"| {host.upper() if host=='nas' else 'Arch'} | `{t}` | `{image.removeprefix('sha256:')[:12]}` |")
add()
add('The deployed application continues its own backfill. The release monitor exited. The health checks and database queries used no user credentials. Only the application generated production previews and changed metadata.')
report.write_text(head.rstrip()+'\n\n'+'\n'.join(out)+'\n')
