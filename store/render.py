"""Rifà la grafica per Google Play dagli scatti che stanno in raw/: python store/render.py

Le tavole le disegna boards.html, qui si esportano soltanto. Servono Chrome e Pillow.
"""

import pathlib
import subprocess
import sys
import tempfile

from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent
CHROMES = [
    r"C:\Program Files\Google\Chrome\Application\chrome.exe",
    "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
    "/usr/bin/google-chrome",
]
BOARDS = {"icon": (512, 512), "featureGraphic": (1024, 500)} | {f"phoneScreenshots/{n}": (1080, 1920) for n in range(1, 7)}


def main():
    chrome = next((path for path in CHROMES if pathlib.Path(path).exists()), None)
    if chrome is None:
        sys.exit("Non trovo Chrome.")
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as profile:
        for lang in ("it-IT", "en-US"):
            for board, (width, height) in BOARDS.items():
                out = HERE / lang / "images" / f"{board}.png"
                out.parent.mkdir(parents=True, exist_ok=True)
                url = (HERE / "boards.html").as_uri() + f"?board={board}&lang={lang}"
                options = ["--headless=new", "--disable-gpu", "--no-first-run", "--hide-scrollbars", "--force-device-scale-factor=1"]
                options += ["--allow-file-access-from-files", "--virtual-time-budget=4000", f"--user-data-dir={profile}"]
                subprocess.run([chrome, *options, f"--window-size={width},{height}", f"--screenshot={out}", url], check=True, capture_output=True)
                if board == "icon":  # Google Play la vuole a 32 bit, e Chrome toglie la trasparenza che non serve
                    Image.open(out).convert("RGBA").save(out, optimize=True)
                print(out.relative_to(HERE))


if __name__ == "__main__":
    main()
