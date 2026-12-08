"""Browser-based pilot acceptance on an isolated, running Compose environment."""
import os
import re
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
    finally:
        club.close()
        ade.close()

def public_checks(browser, width, height, label):
    page = browser.new_page(viewport={"width": width, "height": height}, is_mobile=(width < 500), has_touch=(width < 500))
    errors = []
    page.on("pageerror", lambda error: errors.append(str(error)))
    try:
        visit(page, "/")
        expect(page.get_by_role("link", name=TITLE, exact=True)).to_be_visible()
        layout(page, label + "-public-home")
        page.locator('input[name="q"]').fill("recette navigateur")
        page.get_by_role("button", name="Rechercher", exact=True).click()
        expect(page.get_by_role("link", name=TITLE, exact=True)).to_be_visible()
        page.get_by_role("link", name=TITLE, exact=True).click()
        expect(page.get_by_role("heading", name=TITLE)).to_be_visible()
        layout(page, label + "-event")
        page.get_by_role("link", name="Voir le club").click()
        expect(page.get_by_role("heading", name="Club démo", exact=True)).to_be_visible()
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
            for width, height, label in [(1440, 900, "desktop"), (390, 844, "mobile")]:
                public_checks(browser, width, height, label)
                private_checks(browser, width, height, label)
        finally:
            browser.close()
    print("OK: real Chromium acceptance, desktop/mobile layouts, publication, search, calendar and logout", flush=True)

if __name__ == "__main__":
    main()
