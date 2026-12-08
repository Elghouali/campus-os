"""Bounded loopback-only CI benchmark; not a production capacity certification."""
import concurrent.futures
import json
import math
import os
import subprocess
import time
from pathlib import Path
from urllib.request import build_opener, ProxyHandler

BASE = "http://127.0.0.1:" + os.environ.get("WEB_PORT", "8080")
OUT = Path("acceptance-results")
OUT.mkdir(exist_ok=True)
PATHS = ["/", "/clubs", "/events", "/calendar?month=2032-05", "/?q=Campus"]

def fetch(path):
    start = time.perf_counter()
    try:
        with build_opener(ProxyHandler({})).open(BASE + path, timeout=8) as response:
            response.read()
            return {"path":path,"status":response.status,"ms":round((time.perf_counter()-start)*1000,2)}
    except OSError as error:
        return {"path":path,"status":0,"ms":round((time.perf_counter()-start)*1000,2),"error":type(error).__name__}

def percentile(values, p):
    return sorted(values)[max(0, math.ceil(len(values)*p)-1)]

def stats():
    ids = subprocess.check_output(["docker","compose","ps","-q"],text=True).split()
    if not ids:
        return []
    raw = subprocess.check_output(["docker","stats","--no-stream","--format","{{json .}}",*ids],text=True)
    return [json.loads(line) for line in raw.splitlines() if line.strip()]

def main():
    for path in PATHS:
        assert fetch(path)["status"]==200, f"Warmup failed: {path}"
    started=time.perf_counter()
    with concurrent.futures.ThreadPoolExecutor(max_workers=9) as pool:
        snapshot=pool.submit(stats)
        results=list(pool.map(fetch,PATHS*20))
        resources=snapshot.result()
    elapsed=time.perf_counter()-started
    values=[r["ms"] for r in results]
    report={"requests":len(results),"workers":8,"errors":sum(r["status"]!=200 for r in results),
            "p50_ms":percentile(values,.5),"p95_ms":percentile(values,.95),"max_ms":max(values),
            "elapsed_seconds":round(elapsed,2),"requests_per_second":round(len(results)/elapsed,2),
            "containers":resources,"details":results,"scope":"loopback CI, small demo dataset, public reads"}
    (OUT/"performance.json").write_text(json.dumps(report,indent=2),encoding="utf-8")
    print(json.dumps({k:v for k,v in report.items() if k not in ("details","containers")},indent=2),flush=True)
    assert report["errors"]==0, "HTTP errors under pilot load"
    assert report["p95_ms"]<=3000, "Pilot latency budget exceeded (p95 > 3s)"

if __name__=="__main__":
    main()
