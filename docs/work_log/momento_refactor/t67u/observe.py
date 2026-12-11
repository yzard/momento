"""Read-only NAS release evidence. Stream JSON lines to the workstation."""
import datetime as dt
import json
import os
import pathlib
import sqlite3
import subprocess
import sys
import time

root = pathlib.Path("/data/docker/data/momento")
db = sqlite3.connect(f"file:{root}/database.sqlite?mode=ro", uri=True, timeout=5)
db.execute("PRAGMA query_only=ON")
candidates = """FROM media m JOIN media_metadata mm ON mm.media_id=m.id
JOIN media_metadata_jobs j ON j.media_id=m.id WHERE m.import_state='imported'
AND m.media_type='image' AND mm.preview_path IS NULL AND j.status='completed'
AND EXISTS (SELECT 1 FROM media_access a WHERE a.media_id=m.id AND a.deleted_at IS NULL)"""

def run(*args):
    return subprocess.check_output(args, text=True, timeout=35).strip()

def emit(kind, **values):
    print(json.dumps(dict(time=dt.datetime.now().astimezone().isoformat(timespec="seconds"),kind=kind,**values)),flush=True)

def snapshot():
    count = db.execute("SELECT COUNT(*) "+candidates).fetchone()[0]
    jobs = dict(db.execute("SELECT status,COUNT(*) FROM media_metadata_jobs GROUP BY status"))
    failures = list(db.execute("SELECT media_id,substr(last_error,1,200) FROM media_metadata_jobs WHERE status='failed' ORDER BY media_id"))
    stats = run("docker","stats","--no-stream","--format","{{.CPUPerc}}|{{.MemUsage}}","momento-api")
    emit("snapshot",remaining=count,jobs=jobs,failures=failures,cpu=stats.split("|")[0],memory=stats.split("|")[1],disk=run("df","-h","/data").splitlines()[-1])

mode = sys.argv[1]
if mode == "baseline":
    snapshot()
    ids = [r[0] for r in db.execute("SELECT m.id "+candidates+" ORDER BY m.id")]
    emit("baseline_ids",ids=ids)
elif mode == "monitor":
    app_pid = next(int(line.split()[0]) for line in run("docker","top","momento-api","-eo","pid,comm").splitlines()[1:] if line.split()[1]=="momento-api")
    task = pathlib.Path(f"/proc/{app_pid}/task")
    tid = min(int(f.name) for f in task.iterdir() if (f / "comm").read_text().strip().startswith("momento-sqlite-"))
    stat = task / str(tid) / "stat"
    hz = os.sysconf("SC_CLK_TCK")
    start = time.monotonic()
    last_ticks = None
    for step in range(901):
        time.sleep(max(0, start+2*step-time.monotonic()))
        now = time.monotonic()
        fields = stat.read_text().split(") ",1)[1].split()
        ticks = int(fields[11]) + int(fields[12])
        percent = None if last_ticks is None else round(100*(ticks-last_ticks)/((now-last_time)*hz),2)
        emit("writer",elapsed=round(now-start,3),pid=app_pid,tid=tid,ticks=ticks,hz=hz,cpu=percent)
        last_time, last_ticks = now,ticks
        if step%30==0:
            snapshot()
elif mode == "samples":
    ids = json.loads(sys.argv[2])
    rows = list(db.execute("""SELECT m.id,m.mime_type,m.file_path,mm.preview_path,m.file_size
           FROM media m JOIN media_metadata mm ON m.id=mm.media_id
           WHERE m.id IN (SELECT value FROM json_each(?)) AND mm.preview_path IS NOT NULL
           ORDER BY m.file_size DESC""",(json.dumps(ids),)))
    emit("published", baseline_ids_with_preview=len(rows))
    selected = {}
    for row in rows:
        if len(selected.setdefault(row[1],[])) < (3 if row[1]=="image/jpeg" else 2):
            selected[row[1]].append(row)
    for group in selected.values():
        for mid,mime,src,dst,_ in group:
            original = pathlib.Path("/data/originals")/src
            preview = pathlib.Path("/data/previews")/dst
            def identify(path):
                result = subprocess.run(["docker","exec","momento-api","identify","-ping","-format","%m %w %h",str(path)+"[0]"],text=True,capture_output=True,timeout=35,check=True)
                if result.stderr.strip():
                    emit("identify_warning",media_id=mid,source="original" if path==original else "preview",xml_parse_warning="warning/xml-tree.c" in result.stderr)
                return result.stdout.strip()
            a,b = identify(original), identify(preview)
            assert b.split()[0]=="JPEG" and sorted(a.split()[1:])==sorted(b.split()[1:]),(mid,a,b)
            encoding = run("docker","exec","momento-api","identify","-ping","-format","%Q %[interlace] %[jpeg:sampling-factor]",str(preview))
            assert encoding.startswith("90 None "), (mid,encoding)
            emit("sample",encoding=encoding,media_id=mid,mime=mime,original_bytes=int(run("docker","exec","momento-api","stat","-c","%s",str(original))),preview_bytes=int(run("docker","exec","momento-api","stat","-c","%s",str(preview))),original=a,preview=b)
    assert len(rows)>=3
else:
    raise ValueError("Unknown evidence mode")
db.close()
