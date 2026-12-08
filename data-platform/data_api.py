"""Read-only pilot observability API: bounded queries, no access to business databases."""
import base64
import concurrent.futures
import hmac
import html
import json
import math
import os
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlencode, urlsplit
from urllib.request import build_opener, ProxyHandler, HTTPRedirectHandler

class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None

def upstream_open(url, timeout):
    return build_opener(ProxyHandler({}), NoRedirect()).open(url, timeout=timeout)

SERVICES = ("campus", "inventory")
QUERIES = {
    "up": 'up{job="campus"}',
    "cpu": 'process_cpu_usage{job="campus"}',
    "container_cpu": 'rate(campus_container_cpu_seconds_total{job="campus"}[2m])',
    "container_memory": 'campus_container_memory_current_bytes{job="campus"}',
    "heap": 'sum by(service)(jvm_memory_used_bytes{job="campus",area="heap"})',
    "threads": 'jvm_threads_live_threads{job="campus"}',
    "db_connections": 'sum by(service)(hikaricp_connections_active{job="campus"})',
    "rps": 'sum by(service)(rate(http_server_requests_seconds_count{job="campus"}[2m]))',
    "p95": 'histogram_quantile(0.95,sum by(service,le)(rate(http_server_requests_seconds_bucket{job="campus"}[2m])))',
    "errors": 'sum by(service)(rate(http_server_requests_seconds_count{job="campus",status=~"5.."}[2m]))',
}
LABELS = {"up":"Scrape availability", "cpu":"JVM process CPU", "container_cpu":"Container CPU cores", "container_memory":"Container RAM", "heap":"JVM heap", "threads":"Live threads", "db_connections":"Active DB connections", "rps":"HTTP requests/s", "p95":"HTTP P95", "errors":"HTTP 5xx/s"}
def finite(v):
    try:
        n=float(v)
        return n if math.isfinite(n) else None
    except (ValueError,TypeError):
        return None

def parse_vector(payload):
    if payload.get("status")!="success" or payload.get("data",{}).get("resultType")!="vector":
        raise ValueError("Invalid response")
    values={}
    for row in payload["data"]["result"]:
        service=row["metric"].get("service")
        if service not in SERVICES:
            continue
        if service in values:
            raise ValueError("Ambiguous metric series")
        values[service]=finite(row["value"][1])
    return values

def query(name, origin):
    if name not in QUERIES:
        raise ValueError("Unknown metric")
    url=origin+"/api/v1/query?"+urlencode({"query":QUERIES[name]})
    with upstream_open(url, timeout=4) as response:
        data=response.read(1_000_001)
    if len(data)>1_000_000:
        raise ValueError("Oversized response")
    return parse_vector(json.loads(data))

class Snapshot:
    def __init__(self, origin):
        self.origin=origin
        self.lock=threading.Lock()
        self.data=None
        self.at=0
    def get(self):
        with self.lock:
            if self.data is not None and time.monotonic()-self.at<10:
                return self.data
            def read(name):
                try:return name,query(name,self.origin),None
                except (OSError,ValueError,KeyError,TypeError,IndexError,AttributeError):return name,{},"unavailable"
            with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
                results=list(pool.map(read,QUERIES))
            metrics={s:{name:values.get(s) for name,values,error in results} for s in SERVICES}
            # Never display an old application sample as a live value for a down target.
            for row in metrics.values():
                if row["up"]!=1:
                    for key in row:
                        if key!="up":row[key]=None
            self.data={"observed_at":int(time.time()),"services":metrics,"unavailable_queries":[n for n,v,e in results if e],"sample_period_seconds":15}
            self.at=time.monotonic()
            return self.data

def display(name,value):
    if value is None:return "No data"
    if name=="up":return "UP" if value==1 else "DOWN"
    if name=="cpu":return f"{value*100:.1f}%"
    if name in ("container_memory","heap"):return f"{value/1048576:.1f} MiB"
    if name=="p95":return f"{value*1000:.1f} ms"
    return f"{value:.2f}"

def dashboard(data):
    esc=html.escape
    cards=[]
    for service,row in data["services"].items():
        metrics="".join(f'<div class="metric"><dt>{esc(LABELS[k])}</dt><dd>{esc(display(k,row.get(k)))}</dd></div>' for k in QUERIES)
        cards.append(f'<section><h2>{esc(service.title())}</h2><dl>{metrics}</dl></section>')
    warning="Some metrics are unavailable. No data is not zero." if data["unavailable_queries"] else "Missing samples remain unknown; rates require multiple scrapes."
    return ('<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">'
            '<title>Campus Data Platform</title><style>body{font:16px system-ui;background:#101827;color:#e7edf5;margin:0}main{max-width:1050px;margin:auto;padding:24px}h1{font-size:2rem}h2{color:#7dd3fc}section{background:#192538;padding:20px;border-radius:12px;margin:16px 0}dl{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(100%,180px),1fr));gap:12px}.metric{background:#111b2b;border-radius:8px;padding:12px}dt{color:#a7b9d0;font-size:.85rem}dd{margin:8px 0 0;font-weight:700;font-size:1.3rem}a{color:#7dd3fc}p{color:#a7b9d0}</style></head><body><main>'
            '<p>ENSET CAMPUS / DATA PLATFORM</p><h1>Observability overview</h1><p>Private pilot · live infrastructure and service metrics · 15-second scrape</p>'
            +f'<p>{esc(warning)} Last fetched: {esc(time.strftime("%Y-%m-%d %H:%M:%S UTC",time.gmtime(data["observed_at"])))}</p><a href="/">Refresh</a> · <a href="/api/overview">JSON API</a>'
            +"".join(cards)+"</main></body></html>").encode()

class Server(ThreadingHTTPServer):
    daemon_threads=True
    def __init__(self,address,handler,password,snapshot):
        super().__init__(address,handler)
        self.secret=b"Basic "+base64.b64encode(("data-admin:"+password).encode())
        self.snapshot=snapshot
        self.slots=threading.BoundedSemaphore(12)
    def process_request(self,request,client_address):
        if not self.slots.acquire(blocking=False):
            self.shutdown_request(request)
            return
        try:super().process_request(request,client_address)
        except BaseException:
            self.slots.release()
            raise
    def process_request_thread(self,request,client_address):
        try:
            request.settimeout(8)
            super().process_request_thread(request,client_address)
        finally:self.slots.release()

class Handler(BaseHTTPRequestHandler):
    def log_message(self,format,*args):
        # Do not log Authorization headers or arbitrary query strings.
        pass
    def send(self,status,body,content_type="text/plain; charset=utf-8",challenge=False):
        self.send_response(status)
        self.send_header("Content-Type",content_type)
        self.send_header("Content-Length",str(len(body)))
        self.send_header("Cache-Control","no-store")
        self.send_header("X-Content-Type-Options","nosniff")
        self.send_header("X-Frame-Options","DENY")
        self.send_header("Content-Security-Policy","default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'; base-uri 'none'")
        if challenge:self.send_header("WWW-Authenticate",'Basic realm="Campus Data Platform"')
        self.end_headers()
        self.wfile.write(body)
    def do_GET(self):
        supplied=self.headers.get_all("Authorization",[])
        if len(supplied)!=1 or not hmac.compare_digest(supplied[0].encode("utf-8"),self.server.secret):
            return self.send(401,b"Authentication required",challenge=True)
        if self.path not in ("/","/api/overview"):
            return self.send(404,b"Not found")
        data=self.server.snapshot.get()
        if self.path=="/api/overview":
            return self.send(200,json.dumps(data,allow_nan=False).encode(),"application/json")
        return self.send(200,dashboard(data),"text/html; charset=utf-8")
    def do_POST(self):
        self.send(405,b"Read-only API")

def main():
    password=os.environ["DATA_ADMIN_PASSWORD"]
    if len(password)<24 or len(password)>128:
        raise ValueError("DATA_ADMIN_PASSWORD must contain 24-128 characters")
    origin=os.environ.get("PROMETHEUS_URL","http://prometheus:9090")
    parts=urlsplit(origin)
    if parts.scheme not in ("http","https") or not parts.hostname or parts.username or parts.password or parts.query or parts.fragment or parts.path not in ("","/"):
        raise ValueError("Invalid configured Prometheus origin")
    Server(("0.0.0.0",8090),Handler,password,Snapshot(origin.rstrip("/"))).serve_forever()

if __name__=="__main__":
    main()
