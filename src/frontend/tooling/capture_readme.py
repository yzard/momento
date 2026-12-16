"""Capture the running WebGUI against the disposable README demo API."""

import argparse
from pathlib import Path

from playwright.sync_api import sync_playwright


def capture(url, executable, output):
    output.mkdir(parents=True, exist_ok=True)
    with sync_playwright() as playwright:
        browser = playwright.chromium.launch(executable_path=executable, headless=True)
        try:
            page = browser.new_page(viewport={"width": 1500, "height": 960},
                                    device_scale_factor=1, color_scheme="dark", reduced_motion="reduce")
            page.goto(url, wait_until="networkidle")
            page.wait_for_function("document.querySelectorAll('img').length >= 8")
            page.wait_for_function("[...document.images].filter(i => i.naturalWidth > 100).length >= 8")
            page.wait_for_timeout(1_000)
            page.screenshot(path=str(output / "web-timeline.png"))
            page.get_by_role("link", name="Places", exact=True).click()
            page.mouse.move(1490, 950)
            page.get_by_text("Lake Tekapo", exact=False).wait_for()
            page.wait_for_load_state("networkidle")
            page.wait_for_timeout(1_000)
            page.screenshot(path=str(output / "web-places.png"))
        finally:
            browser.close()


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", required=True)
    parser.add_argument("--browser", required=True)
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    capture(args.url, args.browser, args.output)
