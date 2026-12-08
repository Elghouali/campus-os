"""Verify real metric ingestion and failure isolation against an ephemeral Compose stack."""
import base64,json,os,subprocess,time
from urllib.request import Request,build_opener,ProxyHandler
urlopen=build_opener(ProxyHandler({})).open
from urllib.error import HTTPError
base="http://127.0.0.1:"+os.environ.get("DATA_PORT","8090")
campus="http://127.0.0.1:"+os.environ.get("WEB_PORT","8080")
token=base64.b64encode(("data-admin:"+os.environ["DATA_ADMIN_PASSWORD"]).encode()).decode()
def snapshot():
    with urlopen(Request(base+"/api/overview",headers={"Authorization":"Basic "+token}),timeout=20) as r:return json.load(r)
def wait_until(check,seconds=120):
    deadline=time.monotonic()+seconds
    while time.monotonic()<deadline:
        try:
            if check():return
        except OSError:pass
        time.sleep(3)
    raise RuntimeError("Expected telemetry state not observed")
def main():
    def ready():
        d=snapshot()["services"]
        return all(r["up"]==1 and r["heap"] is not None and r["container_memory"] is not None for r in d.values())
    try:
        wait_until(ready)
    except RuntimeError:
        # Diagnostics are intentionally confined to the ephemeral CI stack.
        # Do not print scrape credentials, authorization headers or raw logs.
        try: print("Last API snapshot:",json.dumps(snapshot()),flush=True)
        except Exception as e: print("Data API request failed:",type(e).__name__,str(e),flush=True)
        probe = """
import json
from urllib.request import urlopen
from urllib.parse import urlencode
from data_api import QUERIES
origin='http://prometheus:9090'
import http.client
c=http.client.HTTPConnection('127.0.0.1',8090,timeout=5)
c.request('GET','/api/overview')
print('Container-local unauthenticated HTTP status:',c.getresponse().status)
with urlopen(origin+'/api/v1/targets',timeout=5) as r:
    targets=json.load(r)['data']['activeTargets']
for t in targets:
    print('Target:',json.dumps({k:t.get(k) for k in ('labels','health','lastError','lastScrape','lastScrapeDuration')}))
for name in ('up','heap','container_memory'):
    with urlopen(origin+'/api/v1/query?'+urlencode({'query':QUERIES[name]}),timeout=5) as r:
        print('Query:',name,json.dumps(json.load(r)))
with urlopen(origin+'/api/v1/label/__name__/values',timeout=5) as r:
    names=json.load(r)['data']
print('Matching metric names:',[n for n in names if n.startswith(('campus_container','jvm_memory','process_cpu'))])
"""
        subprocess.run(["docker","compose","-f","compose.yaml","-f","compose.data.yaml","exec","-T","data-api","python","-c",probe],check=False)
        raise
    try:urlopen(base+"/api/overview",timeout=10)
    except HTTPError as e:assert e.code==401
    else:raise RuntimeError("Anonymous metrics leaked")
    # No actuator access on the public campus port.
    try:urlopen(campus+"/actuator/prometheus",timeout=10)
    except HTTPError as e:assert e.code in (401,403,404)
    else:
        # A redirect to the login page is acceptable; metric content never is.
        with urlopen(campus+"/actuator/prometheus",timeout=10) as r:assert b"jvm_memory_used_bytes" not in r.read()
    subprocess.run(["docker","compose","-f","compose.yaml","-f","compose.data.yaml","stop","prometheus","data-api"],check=True)
    with urlopen(campus+"/",timeout=10) as r:assert r.status==200
    print("OK: real metrics, protected API, independent Campus operation",flush=True)
if __name__=="__main__":main()
