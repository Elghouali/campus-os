"""Verify the public V1 path against the running demo Compose stack."""
import argparse
import http.cookiejar
from html.parser import HTMLParser
import os
import re
import time
from urllib.error import URLError
from urllib.parse import urlencode, urlparse
from urllib.request import HTTPCookieProcessor, ProxyHandler, build_opener


class CsrfInput(HTMLParser):
    token = None

    def handle_starttag(self, tag, attrs):
        attributes = dict(attrs)
        if tag == "input" and attributes.get("name") == "_csrf":
            self.token = attributes.get("value")


def require(condition, message):
    if not condition:
        raise RuntimeError(message)


def authenticated_dashboard(base, username, password):
    client = build_opener(ProxyHandler({}), HTTPCookieProcessor(http.cookiejar.CookieJar()))
    query = urlencode({"date": "2026-12-16", "start": "10:00", "end": "12:00"})
    dashboard_url = f"{base}/disponibilites?{query}"
    with client.open(dashboard_url, timeout=6) as response:
        require(urlparse(response.url).path == "/login", "Anonymous dashboard request did not go to login")
        parser = CsrfInput()
        parser.feed(response.read().decode("utf-8"))
    require(parser.token, "Login form omitted its CSRF token")
    form = urlencode({"username": username, "password": password, "_csrf": parser.token}).encode()
    with client.open(f"{base}/login", data=form, timeout=8) as response:
        require(urlparse(response.url).path == "/disponibilites", f"{username}: login failed")
    with client.open(dashboard_url, timeout=8) as response:
        require(urlparse(response.url).path == "/disponibilites", f"{username}: session not retained")
        return response.read().decode("utf-8")


def check_online(html):
    require("Disponibilité non vérifiée" not in html, "Inventory is not ready")
    cards = re.findall(r"<article\b[^>]*>(.*?)</article>", html, flags=re.DOTALL)
    for resource, expected in (
        ("Salle démo A", "Occupée"),
        ("Salle démo B", "Disponible"),
        ("Salle démo C", "Indisponible"),
        ("Terrain démo", "Disponible"),
        ("Micros démo", "1 / 3"),
    ):
        require(any(f">{resource}<" in card and expected in card for card in cards),
                f"Unexpected dashboard result for {resource}")


def check_offline(html):
    require("Disponibilité non vérifiée" in html, "Inventory outage was not reported")
    require("<article" not in html, "Dashboard showed availability cards during an outage")


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("mode", choices=("online", "offline"))
    args = parser.parse_args()
    port = int(os.environ.get("WEB_PORT", "8080"))
    base = f"http://127.0.0.1:{port}"
    deadline = time.monotonic() + 90
    while True:
        try:
            club = authenticated_dashboard(base, "club-demo", os.environ["CLUB_DEMO_PASSWORD"])
            if args.mode == "online":
                check_online(club)
                check_online(authenticated_dashboard(base, "ade-demo", os.environ["ADE_DEMO_PASSWORD"]))
            else:
                check_offline(club)
            print(f"OK: {args.mode} dashboard on {base}", flush=True)
            return
        except (OSError, RuntimeError, URLError) as error:
            if time.monotonic() >= deadline:
                raise RuntimeError(f"Compose smoke test failed: {error}") from error
            time.sleep(2)


if __name__ == "__main__":
    main()
