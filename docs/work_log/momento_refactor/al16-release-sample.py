import os
import pathlib
import subprocess
import sys
import time

old_pid = int(sys.argv[1])
limit = time.monotonic() + 42 * 60
r = pathlib.Path(__file__).parent
stop = r / "al16-release-stop-sampling"
if stop.exists():
    sys.exit("Sampling stop marker already exists")
ssh = ["ssh", "-oBatchMode=yes", "-oConnectTimeout=4", "nas"]
pid = None
while time.monotonic() < limit and not stop.exists():
    top = subprocess.run(ssh + ["docker top momento-api -eo pid,comm"], capture_output=True, text=True)
    pids = [int(fields[0]) for line in top.stdout.splitlines()
            if len(fields := line.split()) == 2 and fields[1] == "momento-api" and fields[0].isdigit()]
    if pids and pids[0] != old_pid:
        pid = pids[0]
        break
    time.sleep(0.15)
if pid is None:
    sys.exit("No replacement process observed")
remote = """
import os, sys, time
from pathlib import Path
pid = int(sys.argv[1])
tasks = Path(f"/proc/{pid}/task")
start = time.monotonic()
while tasks.exists() and time.monotonic() - start < 90:
    tids = []
    for path in tasks.iterdir():
        try:
            if (path / "comm").read_text().strip().startswith("momento-sqlite-"):
                tids.append(int(path.name))
        except FileNotFoundError:
            pass
    if tids:
        break
    time.sleep(0.03)
tid = min(tids)
stat = tasks / str(tid) / "stat"
print("epoch monotonic pid tid utime stime hz", flush=True)
next_read = time.monotonic()
while stat.exists() and next_read - start < 42 * 60:
    fields = stat.read_text().rsplit(")", 1)[1].split()
    print(time.time(), time.monotonic(), pid, tid, fields[11], fields[12], os.sysconf("SC_CLK_TCK"), flush=True)
    next_read += 2
    time.sleep(max(0, next_read - time.monotonic()))
"""
import shlex
with subprocess.Popen(ssh + ["python3 -u -c " + shlex.quote(remote) + " " + str(pid)],
                      stdout=subprocess.PIPE, text=True) as sampler:
    try:
        for line in sampler.stdout:
            print(line, end="", flush=True)
            if stop.exists() or time.monotonic() >= limit:
                break
    finally:
        if sampler.poll() is None:
            sampler.terminate()
        sampler.wait(timeout=8)
