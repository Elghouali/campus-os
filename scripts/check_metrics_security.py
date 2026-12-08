"""Exercise management authorization from a disposable client on telemetry network."""
import json,os,subprocess
prefix=["docker","compose","-f","compose.yaml","-f","compose.data.yaml"]
cid=subprocess.check_output(prefix+["ps","-q","prometheus"],text=True).strip()
details=json.loads(subprocess.check_output(["docker","inspect",cid],text=True))[0]
network=next(n for n in details["NetworkSettings"]["Networks"] if n.endswith("_telemetry"))
probe=r"""
import os,base64,http.client,time
def get(host,path,credentials=None):
    c=http.client.HTTPConnection(host,9091,timeout=10)
    headers={}
    if credentials:
        headers['Authorization']='Basic '+base64.b64encode(credentials.encode()).decode()
    c.request('GET',path,headers=headers)
    r=c.getresponse()
    status=r.status
    body=r.read()
    c.close()
    return status,body
good='metrics-scraper:'+os.environ['METRICS_PASSWORD']
bad=[None,'metrics-scraper:wrong-password','club-demo:'+os.environ['CLUB_DEMO_PASSWORD'],'ade-demo:'+os.environ['ADE_DEMO_PASSWORD'],'inventory-client:'+os.environ['INVENTORY_API_PASSWORD']]
for host in ('reservation-service','inventory-service'):
    deadline=time.monotonic()+120
    while True:
        try:
            status,body=get(host,'/actuator/prometheus',good)
            break
        except (ConnectionError,TimeoutError):
            if time.monotonic()>=deadline:
                raise RuntimeError(f"{host}: management port never became reachable")
            time.sleep(2)
    assert status==200 and b'jvm_memory_used_bytes' in body,(host,status)
    for credentials in bad:
        status,body=get(host,'/actuator/prometheus',credentials)
        assert status in (401,403), (host,status)
    status,body=get(host,'/actuator/prometheus',good)
    assert status==200 and b'jvm_memory_used_bytes' in body,(host,status)
    status,_=get(host,'/actuator/env',good)
    assert status in (401,403,404),(host,status)
    status,_=get(host,'/actuator/health',good)
    assert status==200,(host,status)
print('OK: monitoring role isolation and restricted actuator endpoints',flush=True)
"""
args=["docker","run","--rm","--network",network,"--cap-drop","ALL","--security-opt","no-new-privileges"]
for name in ("METRICS_PASSWORD","CLUB_DEMO_PASSWORD","ADE_DEMO_PASSWORD","INVENTORY_API_PASSWORD"):args+=["-e",name]
subprocess.run(args+["python:3.12-slim","python","-c",probe],check=True)
