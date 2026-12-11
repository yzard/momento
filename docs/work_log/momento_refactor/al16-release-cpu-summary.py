from datetime import datetime, timezone
from pathlib import Path
import sys

def utc(t):
    return datetime.fromtimestamp(t, timezone.utc).isoformat(timespec="seconds")

rows = []
for line in Path(sys.argv[1]).read_text().splitlines()[1:]:
    t, mono, pid, tid, u, s, hz = line.split()
    rows.append((float(t), float(mono), int(u), int(s)))
if len(rows) < 2:
    raise SystemExit("Waiting for two samples")
first, last = rows[0], rows[-1]
hz = int(hz)
print("PID", pid, "TID", tid, "ticks/s", hz, "samples", len(rows))
print("UTC window", utc(first[0]), utc(last[0]), "elapsed_s", round(last[1]-first[1], 2))
print("CPU before first sample", (first[2]+first[3])/hz)
print("Window CPU user, system, total s", (last[2]-first[2])/hz, (last[3]-first[3])/hz, (sum(last[2:])-sum(first[2:]))/hz)
for threshold in (0.5, 0.9):
    best = duration = 0
    peak = 0
    begin = end = None
    for a,b in zip(rows,rows[1:]):
        d = b[1]-a[1]
        usage = (sum(b[2:])-sum(a[2:]))/hz/d
        peak = max(usage, peak)
        if usage >= threshold:
            duration += d
            if duration > best:
                best, end = duration, b[0]
                begin = end-best
        else:
            duration = 0
    print(f"Longest consecutive burst >= {threshold:.0%} of one core: {best:.2f} s", utc(begin) if begin else "", utc(end) if end else "")
print("Max sample CPU %", round(peak*100, 1))
