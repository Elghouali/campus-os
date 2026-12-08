"""Exercise the full public/club/ADE reservation and publication flow in Compose."""
import os
import re
from urllib.parse import urlencode
from urllib.request import build_opener, ProxyHandler, HTTPCookieProcessor
from urllib.error import HTTPError
import http.cookiejar
from smoke_compose import CsrfInput, require

BASE = "http://127.0.0.1:" + os.environ.get("WEB_PORT", "8080")

def browser():
    return build_opener(ProxyHandler({}), HTTPCookieProcessor(http.cookiejar.CookieJar()))

def get(client, path):
    with client.open(BASE + path, timeout=15) as response:
        return response.read().decode()

def post(client, path, form, source):
    token = CsrfInput()
    token.feed(get(client, source))
    require(token.token, f"No CSRF token at {source}")
    data = list(form) if isinstance(form, list) else list(form.items())
    data.append(("_csrf", token.token))
    with client.open(BASE + path, data=urlencode(data).encode(), timeout=20) as response:
        return response.read().decode()

def login(username, password):
    client = browser()
    post(client, "/login", {"username": username, "password": password}, "/login")
    return client

def match(pattern, html):
    result = re.search(pattern, html)
    require(result is not None, f"Missing link: {pattern}")
    return result.group(1)

def main():
    public = browser()
    require("Explorez la vie du campus" in get(public, "/"), "Public home unavailable")
    club = login("club-demo", os.environ["CLUB_DEMO_PASSWORD"])
    ade = login("ade-demo", os.environ["ADE_DEMO_PASSWORD"])
    title = "Campus smoke test event"
    html = post(club, "/club/events", {
        "title": title, "description": "Test description", "start": "2030-05-15T10:00",
        "end": "2030-05-15T11:00", "location": "Salle démo B", "requiresResources": "true"
    }, "/club/home")
    event = match(r'href="/club/events/(\d+)/request"', html)
    require(title not in get(public, "/"), "Draft leaked")
    post(club, f"/club/events/{event}/submit", {}, "/club/home")
    try:
        post(ade, f"/ade/events/{event}/decision", {"decision":"PUBLISHED"}, "/ade/home")
        raise RuntimeError("Unconfirmed event published")
    except HTTPError as error:
        require(error.code in (403, 409), f"Unexpected publication refusal: {error.code}")
    post(club, f"/club/events/{event}/request", [("resource","room-b"),("units","1"),("resource","microphones"),("units","2")], f"/club/events/{event}/request")
    request = match(r'action="/ade/requests/(\d+)"', get(ade, "/ade/requests"))
    post(ade, f"/ade/requests/{request}", {"action":"TRANSMIT","note":"Transmission test"}, "/ade/requests")
    html = post(ade, f"/ade/requests/{request}", {"action":"APPROVE","note":"Accord test"}, "/ade/requests")
    require("CONFIRMED" in html, "Allocation not confirmed")
    post(ade, f"/ade/events/{event}/decision", {"decision":"PUBLISHED"}, "/ade/home")
    require(title in get(public, "/"), "Published event missing")
    post(ade, f"/ade/events/{event}/decision", {"decision":"HIDE"}, "/ade/home")
    require(title not in get(public, "/"), "Hidden event still public")
    require("CONFIRMED" in get(club,"/club/requests"), "Hiding released resources")
    post(ade, f"/ade/events/{event}/decision", {"decision":"RESTORE"}, "/ade/home")
    require(title in get(public, "/"), "Restored event missing")
    post(ade, f"/ade/events/{event}/decision", {"decision":"CANCELLED"}, "/ade/home")
    require(title not in get(public, "/"), "Cancelled reservation still public")
    require("CANCELLED" in get(club, "/club/requests"), "Cancellation not reflected for club")
    activity = get(club, "/club/activity")
    require("CANCELLED" in activity, "Club did not receive cancellation update")
    require("Transmission test" not in activity and "Accord test" not in activity, "Private administrative notes leaked")
    html = post(club, "/club/activity/read", {}, "/club/activity")
    require("0 mise(s) à jour non lue(s)" in html, "Read state not updated")
    csv = get(ade, "/ade/report.csv")
    require("reservation,CANCELLED,1" in csv, "CSV report omitted cancelled reservation")
    print("OK: full public / club / ADE / allocation / notification / reporting workflow", flush=True)

if __name__ == "__main__":
    main()
