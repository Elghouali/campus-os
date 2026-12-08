"""Exercise real HTTP authorization, request correction, and recovery with isolated CI data."""
import os
import re
import secrets
import subprocess
import time
from urllib.error import HTTPError
from urllib.parse import urlencode, urlparse
from smoke_compose import require
from smoke_campus import BASE, browser, get, login, match, post

def denied(action, expected=(403, 404)):
    try:
        action()
    except HTTPError as error:
        require(error.code in expected, f"Unexpected rejection: {error.code}")
        return
    raise RuntimeError("Unauthorized action was accepted")

def record(html, title):
    cards = re.findall(r"<article\b[^>]*>.*?</article>", html, flags=re.DOTALL)
    result = [card for card in cards if title in card]
    require(len(result) == 1, f"Missing or duplicate card for {title}")
    return result[0]

def main():
    public = browser()
    owner = login("club-demo", os.environ["CLUB_DEMO_PASSWORD"])
    ade = login("ade-demo", os.environ["ADE_DEMO_PASSWORD"])
    name = "Security verification club"
    password = secrets.token_hex(16)
    post(ade, "/ade/clubs", {"name": name, "category": "Test", "description": "CI only",
                            "username": "security-other", "password": password}, "/ade/home")
    other = login("security-other", password)
    require(name in get(other, "/club/home"), "Second club login failed")
    denied(lambda: get(other, "/ade/home"))
    denied(lambda: get(other, "/ade/report.csv"))
    denied(lambda: get(ade, "/club/home"))
    with public.open(BASE + "/club/home", timeout=15) as response:
        require(urlparse(response.url).path == "/login", "Anonymous access not redirected")
    denied(lambda: owner.open(BASE + "/club/profile", data=urlencode({"category":"Test","description":"Invalid CSRF"}).encode(), timeout=15))
    title = "Recovery and privacy smoke event"
    html = post(owner, "/club/events", {
        "title": title, "description":"CI private draft", "start":"2031-05-15T10:00",
        "end":"2031-05-15T11:00", "location":"Salle démo B", "requiresResources":"true"
    }, "/club/home")
    event = match(r'href="/club/events/(\d+)/request"', record(html, title))
    denied(lambda: get(other, f"/club/events/{event}/request"))
    denied(lambda: post(other, f"/club/events/{event}/submit", {}, "/club/home"))
    denied(lambda: post(other, f"/club/events/{event}/request", [("resource","room-b"),("units","1")], "/club/home"))
    require(title not in get(other, "/club/home"), "Cross-club event leak")
    require(title not in get(public, "/calendar?month=2031-05"), "Draft leaked to calendar")
    post(owner, f"/club/events/{event}/submit", {}, "/club/home")
    post(owner, f"/club/events/{event}/request", [("resource","room-b"),("units","1")], f"/club/events/{event}/request")
    req = match(r'action="/ade/requests/(\d+)"', record(get(ade, "/ade/requests"), title))
    denied(lambda: post(other, f"/club/requests/{req}/withdraw", {}, "/club/home"), (403,404,409))
    denied(lambda: post(other, f"/ade/requests/{req}", {"action":"TRANSMIT","note":"Unauthorized"}, "/club/home"))
    post(ade, f"/ade/requests/{req}", {"action":"CORRECTION","note":"Please add microphone"}, "/ade/requests")
    require("Please add microphone" in record(get(owner, "/club/requests"),title), "Correction reason missing")
    post(owner, f"/club/events/{event}/request", [("resource","room-b"),("units","1"),("resource","microphones"),("units","1")], f"/club/events/{event}/request")
    post(ade, f"/ade/requests/{req}", {"action":"TRANSMIT","note":"PRIVATE-TRANSMISSION-REFERENCE"}, "/ade/requests")
    require("PRIVATE-TRANSMISSION-REFERENCE" not in get(owner, "/club/requests"), "Administrative note leaked")
    require(title not in get(other, "/club/requests"), "Cross-club reservation leak")
    subprocess.run(["docker","compose","stop","inventory-service"],check=True)
    try:
        html=post(ade,f"/ade/requests/{req}",{"action":"APPROVE","note":"PRIVATE-APPROVAL-REFERENCE"},"/ade/requests")
        require("CONFIRMING" in record(html,title), "Outage falsely finalized reservation")
        require("PRIVATE-APPROVAL-REFERENCE" not in get(owner,"/club/requests"), "Approval note leaked")
        require(title not in get(public,"/"), "Pending event leaked")
    finally:
        subprocess.run(["docker","compose","start","inventory-service"],check=True)
    deadline=time.monotonic()+120
    while "CONFIRMED" not in record(get(ade,"/ade/requests"),title):
        if time.monotonic()>=deadline:
            raise RuntimeError("Automatic recovery did not confirm reservation")
        time.sleep(3)
    post(ade,f"/ade/events/{event}/decision",{"decision":"PUBLISHED"},"/ade/home")
    require(title in get(public,"/calendar?month=2031-05"),"Published event missing from calendar")
    require(title in get(public,"/?q=Recovery"),"Published event missing from search")
    require(title not in get(public,"/?q=NoSuchCampusEventZZZ"),"Search filter ignored")
    post(ade,f"/ade/requests/{req}",{"action":"CANCEL","note":"PRIVATE-CANCEL-REFERENCE"},"/ade/requests")
    require(title not in get(public,"/calendar?month=2031-05"),"Cancelled reservation still visible")
    require("PRIVATE-CANCEL-REFERENCE" not in get(owner,"/club/requests"),"Cancellation note leaked")
    print("OK: cross-club isolation, role boundaries, CSRF, correction, private notes, automatic recovery, search and calendar",flush=True)

if __name__=="__main__":
    main()
