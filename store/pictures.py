"""The pictures of the store page, from the emulator's screenshots: python3 store/pictures.py <folder with the screenshots> <Reem Kufi font files>"""
import asyncio, base64, pathlib, sys
from playwright.async_api import async_playwright

HERE = pathlib.Path(__file__).parent
SHOTS, FONTS = pathlib.Path(sys.argv[1]), pathlib.Path(sys.argv[2])
data = lambda path, kind: f"data:{kind};base64,{base64.b64encode(path.read_bytes()).decode()}"
# name of the screenshot, the words above it, how much of its top is cut off (px of 2400)
PAGES = [
    ("clean_1_reciting", "Recite.<br>It follows every word.", 130),
    ("by_heart_1_pause", "Hide the words.<br>Recite from memory.", 130),
    ("by_heart_2_result", "See which words<br>to check again.", 410),
    ("surahs", "All 114 surahs,<br>without internet.", 130),
]
STAR = "M75.21,75.21 L32.79,75.21 L32.79,32.79 L75.21,32.79 Z M84,54 L54,84 L24,54 L54,24 Z"
WAVE = "M40,50.5 V57.5 M47,47 V61 M54,44 V64 M61,48.5 V59.5 M68,51.5 V56.5"
mark = lambda size, extra="": f'<svg width="{size}" height="{size}" viewBox="20 20 68 68" fill="none" stroke="#FBF6EA" {extra}><path d="{STAR}" stroke-width="2.5" stroke-linejoin="round"/><path d="{WAVE}" stroke-width="3.5" stroke-linecap="round"/></svg>'
CSS = f"""
@font-face {{ font-family: Kufi; src: url({data(FONTS / 'reem-kufi-latin-wght-normal.woff2', 'font/woff2')}); font-weight: 400 700 }}
@font-face {{ font-family: KufiA; src: url({data(FONTS / 'reem-kufi-arabic-wght-normal.woff2', 'font/woff2')}); font-weight: 400 700 }}
* {{ box-sizing: border-box; margin: 0 }}
html, body {{ height: 100% }}
body {{ background: #17613A; color: #FBF6EA; font-family: Kufi, KufiA; word-spacing: .16em; overflow: hidden; position: relative }}
"""


def page(picture, words, cut):
    return f"""<style>{CSS}
    h1 {{ font-size: 88px; font-weight: 600; line-height: 1.16; text-align: center; padding-top: 84px }}
    .phone {{ position: absolute; left: 110px; top: 372px; width: 860px; height: 1600px; overflow: hidden; border-radius: 64px 64px 0 0; border: 10px solid #0E3F25; border-bottom: 0 }}
    .phone img {{ width: 100%; display: block; margin-top: {-cut * 840 / 1080}px }}
    </style><body><h1>{words}</h1><div class="phone"><img src="{data(SHOTS / (picture + '.png'), 'image/png')}"></div>"""


BANNER = f"""<style>{CSS}
    body {{ display: flex; align-items: center; justify-content: center; gap: 56px }}
    .big {{ position: absolute; opacity: .09 }}
    h1 {{ font-size: 112px; font-weight: 600; line-height: 1 }} p {{ font-size: 37px; font-weight: 500; margin-top: 18px }} b {{ font-weight: 600; font-family: KufiA; font-size: 92px; line-height: 1; margin-left: 26px }}
    </style><body>{mark(760, 'class="big" style="right:-250px;top:-130px"')}{mark(236)}<div><h1>Rafiqi<b lang="ar" dir="rtl">رفيقي</b></h1><p>You recite the Quran. It listens.</p></div>"""
ICON = f"""<style>* {{ margin: 0 }} body {{ background: #1B6E3C }}</style><body><svg width="512" height="512" viewBox="13 13 82 82" fill="none" stroke="#fff"><path d="{STAR}" stroke-width="2.5" stroke-linejoin="round"/><path d="{WAVE}" stroke-width="3.5" stroke-linecap="round"/></svg>"""


async def main():
    async with async_playwright() as p:
        browser = await p.chromium.launch(executable_path="/usr/bin/google-chrome", args=["--no-sandbox"])
        async def shoot(html, w, h, name):
            tab = await browser.new_page(viewport={"width": w, "height": h})
            await tab.set_content("<!DOCTYPE html>" + html)
            await tab.evaluate("document.fonts.ready")
            await tab.screenshot(path=HERE / name)
            await tab.close()
        await shoot(ICON, 512, 512, "icon-512.png")
        await shoot(BANNER, 1024, 500, "banner-1024x500.png")
        for i, picture in enumerate(PAGES, 1): await shoot(page(*picture), 1080, 1920, f"{i}.png")
        await browser.close()

asyncio.run(main())
