"""Builds the Google Play pictures. Usage: python3 make_pictures.py <folder of raw pictures>
The raw pictures (<lang>-<n>.png) come from PlayThroughTest#storePictures. Needs Pillow and Google Chrome (it shapes the Arabic)."""
import pathlib, subprocess, sys, tempfile
from PIL import Image

HERE = pathlib.Path(__file__).resolve().parent; REPO = HERE.parent.parent; RAW = pathlib.Path(sys.argv[1]).resolve()
CHROME = "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome"
CAPTIONS = {
    "en": ["Never miss a prayer", "The whole Quran, offline", "Adkar for every moment", "Find the Qibla", "Follow your prayers"],
    "fr": ["Ne manquez aucune prière", "Tout le Coran, hors connexion", "Des adkar pour chaque moment", "Trouvez la Qibla", "Suivez vos prières"],
    "ar": ["لا تفوّت صلاة", "القرآن كاملًا دون إنترنت", "أذكار لكل وقت", "اتجاه القبلة", "تابع صلواتك"],
}
# Play refuses pictures more than twice as tall as wide, hence 1080 x 1920 with the status bar cut off.
PAGE = """<meta charset=utf-8><style>@font-face{font-family:Amiri;src:url('%s')}
body{margin:0;width:1080px;height:1920px;overflow:hidden;background:linear-gradient(160deg,#0E7A5F,#063328);text-align:center}
h1{margin:0;height:270px;display:flex;align-items:center;justify-content:center;color:#fff;font:700 %s}
div{width:860px;height:1650px;margin:auto;border-radius:56px 56px 0 0;overflow:hidden;box-shadow:0 0 0 10px #0a2a21,0 20px 80px #0008}
img{width:860px;margin-top:-100px;display:block}</style><h1 dir=%s>%s</h1><div><img src='%s'></div>"""

with tempfile.TemporaryDirectory() as tmp:
    for lang, captions in CAPTIONS.items():
        out = HERE / f"screenshots-{lang}"; out.mkdir(exist_ok=True)
        for n, caption in enumerate(captions, 1):
            page = pathlib.Path(tmp) / "p.html"; png = out / f"{n}.png"
            font = "104px Amiri" if lang == "ar" else "66px Helvetica Neue"
            page.write_text(PAGE % ((HERE.parent / "app/src/main/res/font/amiri_bold.ttf").as_uri(), font, "rtl" if lang == "ar" else "ltr", caption, (RAW / f"{lang}-{n}.png").as_uri()), "utf-8")
            subprocess.run([CHROME, "--headless", "--disable-gpu", "--hide-scrollbars", f"--user-data-dir={tmp}/chrome", "--window-size=1080,1920", f"--screenshot={png}", page.as_uri()], check=True, capture_output=True, timeout=60)
            Image.open(png).convert("RGB").save(png, optimize=True)
        banner = Image.open(REPO / f"ios/store/creative/header-{lang}.png").convert("RGB"); w, h = banner.size
        cw = 2048; ch = 1000; x = (w - cw) // 2; y = (h - ch) // 2
        banner.crop((x, y, x + cw, y + ch)).resize((1024, 500), Image.LANCZOS).save(HERE / f"feature-{lang}.png", optimize=True)
Image.open(REPO / "ios/Resources/Assets.xcassets/AppIcon.appiconset/icon-1024.png").convert("RGB").resize((512, 512), Image.LANCZOS).save(HERE / "icon-512.png", optimize=True)
