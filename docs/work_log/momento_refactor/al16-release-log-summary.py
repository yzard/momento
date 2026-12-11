import collections
import re
import sys

ansi = re.compile(r"\x1b\[[0-9;]*[A-Za-z]")
lines = [ansi.sub("", line).strip() for line in sys.stdin]
safe_paths = ("user/authenticate", "timeline/list", "trash/list", "admin/file-operations/list")
counts = collections.Counter()
for line in lines:
    if "Starting Momento API on 0.0.0.0:8000" in line:
        print(line.split("Starting Momento API", 1)[0] + "Starting Momento API on 0.0.0.0:8000")
    if "Journal maintenance pass finished" in line:
        values = re.findall(r"(retry_receipts|result_receipts|compacted|pruned)=(\d+)", line)
        print(line.split(" ", 1)[0], "Journal maintenance pass finished", *[f"{k}={v}" for k,v in values])
    if "DatabaseTimeout: interrupted" in line:
        counts["DatabaseTimeout: interrupted"] += 1
    for path in safe_paths:
        if f"/api/v1/{path}" in line:
            status = re.search(r'\bstatus(?:_code)?[=: ]+"?(\d{3})\b', line)
            if status:
                counts[f"/api/v1/{path} HTTP {status[1]}"] += 1
    severity = re.search(r"\b(WARN|ERROR)\b", line)
    if severity:
        # Keep operational text. Omit request arguments, identity fields and paths.
        msg = line.split(severity[0], 1)[1].strip()
        msg = re.split(r'\s+(?:[a-zA-Z_]+)=', msg, maxsplit=1)[0]
        msg = re.sub(r'(?i)(?:bearer|basic|secret|token|password|key)\s*[:=]\s*\S+','[redacted]',msg)
        msg = re.sub(r'\S*[?]\S+|\b[\w+/.=-]{32,}\b','[redacted]',msg)
        if any(ch in msg for ch in ('"', '{', '}')):
            msg = msg.split('"')[0].split('{')[0]
        counts[severity[0] + " " + msg] += 1
for k, v in sorted(counts.items()):
    print(v, k)
print("Total warning/error lines", sum(v for k, v in counts.items() if k.startswith(("WARN ", "ERROR "))))
