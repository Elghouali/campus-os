"""Browser-based pilot acceptance on an isolated, running Compose environment."""
import os
import re
import struct
import zlib
from concurrent.futures import ThreadPoolExecutor
from threading import Barrier
from urllib.request import Request
from smoke_campus import login as http_login, get as http_get
from smoke_compose import CsrfInput
from pathlib import Path
from playwright.sync_api import sync_playwright, expect

BASE = "http://127.0.0.1:" + os.environ.get("WEB_PORT", "8080")
OUT = Path("acceptance-results/screenshots")
OUT.mkdir(parents=True, exist_ok=True)
TITLE = "Atelier Campus — recette navigateur"

def visit(page, path):
    response = page.goto(BASE + path, wait_until="load")
    assert response and response.ok, f"GET {path}: {response.status if response else 'no response'}"
    expect(page.locator("main")).to_be_visible()

def layout(page, label):
    page.evaluate("document.fonts.ready")
    dimensions = page.evaluate("""() => ({
        viewport: document.documentElement.clientWidth,
        width: Math.max(document.documentElement.scrollWidth, document.body.scrollWidth)
    })""")
    page.screenshot(path=str(OUT / (label + ".png")), full_page=True, animations="disabled")
    assert dimensions["width"] <= dimensions["viewport"] + 2, f"{label}: horizontal overflow {dimensions}"
    assert page.locator("h1").count() >= 1, f"{label}: missing page heading"
    print(f"OK layout {label}: {dimensions}", flush=True)

def login(page, username, secret):
    visit(page, "/login")
    page.locator('input[name="username"]').fill(username)
    page.locator('input[name="password"]').fill(os.environ[secret])
    page.get_by_role("button", name="Se connecter").click()
    page.wait_for_url(re.compile(r"/(club|ade)/home$"))
    assert page.url.endswith("/home"), "Authentication failed"

def png(rgb):
    """Small deterministic RGB PNG, no external fixture or image dependency."""
    def chunk(kind, data):
        return struct.pack(">I", len(data)) + kind + data + struct.pack(">I", zlib.crc32(kind + data) & 0xffffffff)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", 16, 16, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress((b"\x00" + bytes(rgb) * 16) * 16)) + chunk(b"IEND", b""))

def upload(form, color):
    form.locator('input[type="file"]').set_input_files({"name": "ci.png", "mimeType": "image/png", "buffer": png(color)})

def accessibility_basics(page):
    # Bounded structural/keyboard checks, not a complete WCAG audit.
    assert page.locator("html").get_attribute("lang") == "fr"
    assert page.title().strip()
    assert page.locator("main").count() == 1
    assert page.locator("h1").count() == 1
    missing = page.locator("main").evaluate("""root => [...root.querySelectorAll('input:not([type=hidden]), select, textarea')]
        .filter(e => e.getClientRects().length && !e.labels?.length && !e.getAttribute('aria-label') && !e.getAttribute('aria-labelledby'))
        .map(e => e.name)""")
    assert not missing, f"Visible controls without labels: {missing}"
    assert page.locator("main img:not([alt])").count() == 0

def create_and_publish(browser):
    club = browser.new_page(viewport={"width": 1440, "height": 900})
    ade = browser.new_page(viewport={"width": 1440, "height": 900})
    try:
        login(club, "club-demo", "CLUB_DEMO_PASSWORD")
        visit(club, "/club/events")
        form = club.locator('form[action="/club/events"]')
        form.locator('[name="title"]').fill(TITLE)
        form.locator('[name="description"]').fill("Atelier fictif pour vérifier les parcours étudiant, club et ADE.")
        form.locator('[name="start"]').fill("2032-05-15T10:00")
        form.locator('[name="end"]').fill("2032-05-15T12:00")
        form.locator('[name="location"]').fill("Lieu externe de test")
        form.locator('[name="requiresResources"]').select_option("false")
        form.get_by_role("button", name="Créer un brouillon").click()
        card = club.locator("article").filter(has_text=TITLE)
        expect(card.locator('[data-status="DRAFT"]')).to_be_visible()
        card.locator("summary").filter(has_text="Modifier le brouillon").click()
        edit = card.locator('form[action$="/edit"]')
        edit.locator('[name="description"]').fill("Description modifiée avant soumission.")
        edit.get_by_role("button", name="Enregistrer le brouillon").click()
        expect(card.locator('[data-status="DRAFT"]')).to_be_visible()
        card.locator("summary").filter(has_text="Ajouter une photo").click()
        photo = card.locator('form[action$="/media"]')
        photo.locator('[name="caption"]').fill("Photo de recette CI")
        upload(photo, (30, 100, 180))
        photo.get_by_role("button", name="Soumettre la photo").click()
        expect(card.locator('[data-status="DRAFT"]')).to_be_visible()
        layout(club, "desktop-club")
        card.get_by_role("button", name="Soumettre à l’ADE").click()
        expect(card.locator('[data-status="SUBMITTED"]')).to_be_visible()
        login(ade, "ade-demo", "ADE_DEMO_PASSWORD")
        visit(ade, "/ade/events")
        card = ade.locator("article").filter(has_text=TITLE)
        expect(card.locator('[data-status="SUBMITTED"]')).to_be_visible()
        card.get_by_role("button", name="Publier", exact=True).click()
        expect(card.locator('[data-status="PUBLISHED"]')).to_be_visible()
        layout(ade, "desktop-ade")
        visit(ade, "/ade/media")
        photo_card = ade.locator("article").filter(has_text="Photo de recette CI")
        expect(photo_card).to_have_count(1)
        photo_card.get_by_role("button", name="Approuver").click()
        expect(photo_card.get_by_role("button", name="Approuver")).to_have_count(0)
    finally:
        club.close()
        ade.close()

def visual_checks(browser):
    club = browser.new_page()
    ade = browser.new_page()
    public = browser.new_page()
    try:
        login(club, "club-demo", "CLUB_DEMO_PASSWORD")
        login(ade, "ade-demo", "ADE_DEMO_PASSWORD")
        visit(club, "/club/profile")
        path = club.get_by_role("link", name="Voir mon profil public").get_attribute("href")
        logo = path + "/visual/LOGO"
        cover = path + "/visual/COVER"
        form = club.locator('form[action="/club/visuals"]')
        for kind, color in [("LOGO", (210, 40, 70)), ("COVER", (50, 110, 200))]:
            form.locator('[name="kind"]').select_option(kind)
            upload(form, color)
            form.get_by_role("button", name="Soumettre le visuel").click()
            expect(club.get_by_text(("Logo" if kind == "LOGO" else "Couverture") + " · En attente", exact=True)).to_be_visible()
        assert public.request.get(BASE + logo).status == 404
        assert public.request.get(BASE + cover).status == 404
        visit(ade, "/ade/media")
        for kind in ("Logo", "Couverture"):
            item = ade.locator("article").filter(has=ade.get_by_role("heading", name=kind, exact=True)).filter(has_text="Club démo")
            expect(item).to_have_count(1)
            item.get_by_role("button", name="Approuver").click()
        old = public.request.get(BASE + logo)
        assert old.status == 200 and old.headers["content-type"] == "image/jpeg"
        assert public.request.get(BASE + cover).status == 200
        visit(public, path)
        expect(public.locator(".profile-ident img")).to_be_visible()
        expect(public.locator(".profile-cover img")).to_be_visible()
        assert public.locator(".profile-ident img").evaluate("(el) => el.complete && el.naturalWidth > 0")
        accessibility_basics(public)

        # Two independent real HTTP sessions send concurrent replacements.
        def replacement(color, barrier):
            client = http_login("club-demo", os.environ["CLUB_DEMO_PASSWORD"])
            token = CsrfInput()
            token.feed(http_get(client, "/club/profile"))
            assert token.token
            boundary = "CampusCIVisualBoundary"
            body = (f"--{boundary}\r\nContent-Disposition: form-data; name=\"_csrf\"\r\n\r\n{token.token}\r\n"
                    f"--{boundary}\r\nContent-Disposition: form-data; name=\"kind\"\r\n\r\nLOGO\r\n"
                    f"--{boundary}\r\nContent-Disposition: form-data; name=\"file\"; filename=\"ci.png\"\r\n"
                    "Content-Type: image/png\r\n\r\n").encode() + png(color) + f"\r\n--{boundary}--\r\n".encode()
            barrier.wait(timeout=20)
            req = Request(BASE + "/club/visuals", data=body, headers={"Content-Type": "multipart/form-data; boundary=" + boundary})
            with client.open(req, timeout=20) as response:
                assert response.status == 200 and response.url.endswith("/club/profile")
        barrier = Barrier(2)
        with ThreadPoolExecutor(max_workers=2) as pool:
            futures = [pool.submit(replacement, color, barrier) for color in [(10, 150, 60), (220, 170, 10)]]
            for future in futures:
                future.result(timeout=45)
        assert public.request.get(BASE + logo).body() == old.body(), "Pending logo replaced approved image"
        visit(ade, "/ade/media")
        logos = ade.locator("article").filter(has=ade.get_by_role("heading", name="Logo", exact=True)).filter(has_text="Club démo")
        expect(logos).to_have_count(2)
        pending = logos.filter(has=ade.get_by_role("button", name="Approuver"))
        expect(pending).to_have_count(1)
        pending.get_by_role("button", name="Approuver").click()
        assert public.request.get(BASE + logo).body() != old.body(), "Approved replacement not served"
        expect(logos).to_have_count(1)
        # Leave populated approved visuals for backup round-trip and screenshots.
        print("OK: real multipart uploads, ADE approval, pending privacy and concurrent visual replacement", flush=True)
    finally:
        club.close()
        ade.close()
        public.close()

def public_checks(browser, width, height, label):
    page = browser.new_page(viewport={"width": width, "height": height}, is_mobile=(width < 500), has_touch=(width < 500))
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    try:
        visit(page, "/")
        expect(page.get_by_role("link", name=TITLE, exact=True)).to_be_visible()
        layout(page, label + "-public-home")
        accessibility_basics(page)
        visit(page, "/clubs")
        accessibility_basics(page)
        page.get_by_label("Rechercher", exact=True).fill("Club démo")
        page.get_by_label("Rechercher", exact=True).press("Enter")
        expect(page.get_by_role("heading", name="Club démo", exact=True)).to_be_visible()
        layout(page, label + "-directory")
        visit(page, "/events")
        accessibility_basics(page)
        layout(page, label + "-events")
        visit(page, "/")
        page.locator('input[name="q"]').fill("recette navigateur")
        page.get_by_role("button", name="Rechercher", exact=True).click()
        expect(page.get_by_role("link", name=TITLE, exact=True)).to_be_visible()
        page.get_by_role("link", name=TITLE, exact=True).click()
        expect(page.get_by_role("heading", name=TITLE)).to_be_visible()
        expect(page.get_by_alt_text("Photo de recette CI")).to_be_visible()
        layout(page, label + "-event")
        page.get_by_role("link", name="Voir le club").click()
        expect(page.get_by_role("heading", name="Club démo", exact=True)).to_be_visible()
        expect(page.get_by_alt_text("Photo de recette CI")).to_be_visible()
        accessibility_basics(page)
        layout(page, label + "-club-profile")
        visit(page, "/calendar?month=2032-05")
        expect(page.get_by_role("link", name=TITLE, exact=True)).to_be_visible()
        layout(page, label + "-calendar")
        visit(page, "/login")
        layout(page, label + "-login")
        page.get_by_role("link", name="Retour au portail public").click()
        expect(page.get_by_role("heading", name="Explorez la vie du campus.")).to_be_visible()
        assert not errors, f"Browser errors: {errors}"
    finally:
        page.close()

def private_checks(browser, width, height, label):
    for username, secret, paths in [
        ("club-demo", "CLUB_DEMO_PASSWORD", ["/club/home", "/club/profile", "/club/events", "/club/gallery", "/club/requests", "/club/activity", "/disponibilites"]),
        ("ade-demo", "ADE_DEMO_PASSWORD", ["/ade/home", "/ade/clubs", "/ade/events", "/ade/requests", "/ade/catalogue", "/ade/report", "/ade/media"]),
    ]:
        page = browser.new_page(viewport={"width": width, "height": height})
        errors = []
        page.on("pageerror", lambda error: errors.append(str(error)))
        try:
            login(page, username, secret)
            for path in paths:
                visit(page, path)
                layout(page, label + "-" + username + "-" + path.strip("/").replace("/", "-"))
                if path in ("/club/profile", "/club/events", "/club/gallery", "/ade/clubs", "/ade/events", "/ade/media"):
                    accessibility_basics(page)
                    expect(page.locator("nav a[aria-current=page]")).to_have_count(1)
            if username == "club-demo":
                visit(page, "/club/home")
            else:
                visit(page, "/ade/home")
            page.get_by_role("button", name="Déconnexion").click()
            expect(page.get_by_role("heading", name="Connexion")).to_be_visible()
            assert not errors, f"Browser errors: {errors}"
        finally:
            page.close()

def main():
    with sync_playwright() as p:
        browser = p.chromium.launch()
        try:
            create_and_publish(browser)
            visual_checks(browser)
            for width, height, label in [(1440, 900, "desktop"), (390, 844, "mobile")]:
                public_checks(browser, width, height, label)
                private_checks(browser, width, height, label)
        finally:
            browser.close()
    print("OK: real Chromium acceptance, desktop/mobile layouts, publication, search, calendar and logout", flush=True)

if __name__ == "__main__":
    main()
