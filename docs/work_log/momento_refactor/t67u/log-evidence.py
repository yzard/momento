import collections
import json
import re
import subprocess
import sys
started = subprocess.check_output(["docker","inspect","--format","{{.State.StartedAt}}","momento-api"],text=True).strip()
cmd=["docker","logs","--since",started,"momento-api"]
counts=collections.Counter()
progress=[]
with subprocess.Popen(cmd,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True,errors="replace") as proc:
    for raw in proc.stdout:
        s=re.sub(r"\x1b\[[0-9;]*m","",raw).strip()
        if "Starting Momento API on 0.0.0.0:8000" in s:
            counts["startup"]+=1
        if re.search(r"\bERROR\b",s):
            counts["error"]+=1
        if "DatabaseTimeout" in s:
            counts["database_timeout"]+=1
        if "metadata processing failed" in s:
            counts["metadata_failure"]+=1
        if "Preview backfill" in s:
            if "Preview backfill progress" in s or "Preview backfill pass finished" in s:
                progress.append(s)
            else:
                counts["backfill_warning"]+=1
    if proc.wait()!=0: raise RuntimeError("Cannot read API logs")
print(json.dumps(dict(started=started,startup=counts["startup"],error=counts["error"],database_timeout=counts["database_timeout"],metadata_failure=counts["metadata_failure"],backfill_warning=counts["backfill_warning"],progress=progress)))
