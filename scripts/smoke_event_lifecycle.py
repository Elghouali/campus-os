"""CI-only real HTTP and PostgreSQL assertions for terminal event compensation."""
import os, subprocess, time
from smoke_campus import BASE,browser,get,login,match,post
from urllib.request import build_opener,ProxyHandler,HTTPRedirectHandler
from urllib.error import HTTPError
from smoke_security_recovery import record,denied
from smoke_compose import require
def sql(service,user,statement):
    return subprocess.check_output(["docker","compose","exec","-T",service,"psql","-X","-At","-v","ON_ERROR_STOP=1","-U",user,"-d",user,"-c",statement],text=True).strip()
def occupancy(req):
    return int(sql("inventory-db","inventory",f"select count(*) from inventory_occupancy where request_key='campus-{int(req)}' and source='CONFIRMED'"))
class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self,req,fp,code,msg,headers,newurl):
        return None
def assert_hidden(event,title):
    client=build_opener(ProxyHandler({}),NoRedirect())
    try:
        with client.open(BASE+f"/events/{event}",timeout=15) as response:
            raise RuntimeError(f"Hidden event returned HTTP {response.status}")
    except HTTPError as error:
        require(error.code==404,f"Hidden event returned {error.code}, expected 404")
        require(title not in error.read().decode(),"Hidden event title leaked in error response")
def main():
    club=login("club-demo",os.environ["CLUB_DEMO_PASSWORD"])
    ade=login("ade-demo",os.environ["ADE_DEMO_PASSWORD"])
    public=browser()
    def create(title,day):
        html=post(club,"/club/events",{"title":title,"description":"CI lifecycle","start":f"2033-05-{day}T10:00","end":f"2033-05-{day}T11:00","location":"Salle démo B","requiresResources":"true"},"/club/home")
        event=match(r'href="/club/events/(\d+)/request"',record(html,title))
        post(club,f"/club/events/{event}/submit",{},"/club/home")
        post(club,f"/club/events/{event}/request",[("resource","room-b"),("units","1")],f"/club/events/{event}/request")
        req=match(r'action="/ade/requests/(\d+)"',record(get(ade,"/ade/requests"),title))
        post(ade,f"/ade/requests/{req}",{"action":"TRANSMIT","note":"CI"},"/ade/requests")
        return event,req
    def decision(event,action):
        return post(ade,f"/ade/events/{event}/decision",{"decision":action},"/ade/home")
    def approve(req):
        return post(ade,f"/ade/requests/{req}",{"action":"APPROVE","note":"CI"},"/ade/requests")
    title="Lifecycle hide restore release"
    event,req=create(title,"15")
    approve(req);decision(event,"PUBLISHED")
    require(occupancy(req)==1,"Expected actual allocation")
    decision(event,"HIDE")
    require(occupancy(req)==1,"Hiding released allocated stock")
    assert_hidden(event,title)
    require(title not in get(public,"/calendar?month=2033-05"),"Hidden event leaked in calendar")
    decision(event,"RESTORE")
    require(title in get(public,f"/events/{event}"),"Restore failed")
    decision(event,"CANCELLED")
    require(occupancy(req)==0,"Cancelled event retained allocation")
    assert_hidden(event,title)
    denied(lambda:approve(req),(403,409))
    denied(lambda:decision(event,"RESTORE"),(403,409))
    title="Lifecycle cancellation during confirmation"
    event,req=create(title,"16")
    subprocess.run(["docker","compose","stop","inventory-service"],check=True)
    try:
        require("CONFIRMING" in record(approve(req),title),"Approval was not durable")
        decision(event,"CANCELLED")
        require(title not in get(public,"/"),"Terminal event visible")
    finally:subprocess.run(["docker","compose","start","inventory-service"],check=True)
    deadline=time.monotonic()+150
    while "CANCELLED" not in record(get(ade,"/ade/requests"),title):
        if time.monotonic()>=deadline:raise RuntimeError("Pending approval compensation not completed")
        time.sleep(3)
    require(occupancy(req)==0,"Recovered confirmation retained allocation")
    title="Lifecycle rejected event"
    event,req=create(title,"17")
    decision(event,"REJECTED")
    require("WITHDRAWN" in record(get(ade,"/ade/requests"),title),"Rejected event still has pending request")
    denied(lambda:approve(req),(403,409))
    require(occupancy(req)==0,"Rejected event allocated stock")
    print("OK: hide preserves stock; restore; terminal cancellation; outage compensation; rejected event",flush=True)
if __name__=="__main__":main()
