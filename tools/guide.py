"""Собирает инструкцию из guide.tsv: страницу docs/index.html и файлы docs/guide.<язык>.md.

Названия кнопок подставляются из strings.tsv, поэтому всегда совпадают с приложением.
Запуск: REPO=владелец/репозиторий python3 tools/guide.py
STANDALONE=путь дополнительно создаёт один файл со встроенными картинками и шрифтом.
"""
import base64, html, os, re

root = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
langs = ['ru', 'en', 'de', 'es', 'it', 'pl', 'zh', 'ko']
names = dict(ru='Русский', en='English', de='Deutsch', es='Español', it='Italiano', pl='Polski', zh='中文', ko='한국어')
repo = os.environ.get('REPO', '')

def table(name):
    rows = [l.rstrip('\n').split('|') for l in open(os.path.join(root, 'tools', name), encoding='utf-8') if l.strip()]
    return {r[0]: dict(zip(langs, r[1:])) for r in rows}

ui, guide = table('strings.tsv'), table('guide.tsv')
sections = [
    ('install', 3, 'ol', []), ('bot', 3, 'ol', []), ('connect', 4, 'ol', ['bot']), ('choose', 4, 'ol', ['launch', 'apps']), ('access', 3, 'ul', ['home']),
    ('reply', 3, 'ul', []), ('pin', 3, 'ul', []), ('phones', 3, 'ul', []), ('hack', 3, 'ol', []), ('trouble', 4, 'ul', []), ('privacy', 3, 'ul', []),
]

def fill(key, lang, bold, esc=lambda s: s):
    def label(m):
        text = esc(ui[m[1]][lang].replace('\u2060', ''))
        return text if m[1] == 'restricted_note' else bold(text)
    return re.sub(r'\{(\w+)\}', label, esc(guide[key][lang]))

def page(asset):
    out = []
    for lang in langs:
        f = lambda k: re.sub(r'(?<![\w/])(/(?:newbot|revoke|phone\d))', r'<code>\1</code>', fill(k, lang, lambda t: f'<b>{t}</b>', html.escape))
        links = ''
        if repo:
            links = (f'<p class="go"><a class="main" href="https://github.com/{repo}/releases/latest">{f("download")}</a>'
                     f'<a href="https://github.com/{repo}">{f("source")}</a></p>')
        out.append(f'<article lang="{"zh-Hans" if lang == "zh" else lang}" data-lang="{lang}"><header><img class="logo" src="{asset("logo.svg")}" alt="" width="64" height="64"><h1>{f("title")}</h1><p class="lead">{f("lead")}</p>{links}</header>')
        for name, n, tag, shots in sections:
            items = ''.join(f'<li>{f(f"{name}_{i}")}</li>' for i in range(1, n + 1))
            pics = ''.join(f'<figure><img loading="lazy" src="{asset(f"img/{lang}-{s}.webp")}" alt="{f("shot_" + s)}" width="380" height="780"><figcaption>{f("shot_" + s)}</figcaption></figure>' for s in shots)
            out.append(f'<section><div class="text"><h2>{f("h_" + name)}</h2><{tag}>{items}</{tag}></div>' + (f'<div class="shots">{pics}</div>' if pics else '') + '</section>')
        out.append('</article>')
    menu = ''.join(f'<a href="#{l}" data-to="{l}" lang="{l}">{names[l]}</a>' for l in langs)
    return f'''<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>SMS2bot</title>
<meta name="description" content="{html.escape(guide["lead"]["en"])}">
<link rel="icon" href="{asset("logo.svg")}">
</head>
<body style="margin:0">
<!-- Всё между метками можно вставить в любой сайт: стили действуют только внутри .s2b -->
<!-- SMS2BOT START -->
<div class="s2b">
<style>
@font-face {{ font-family: Onest; src: url("{asset("onest.woff2")}") format("woff2"); font-weight: 400 800; font-display: swap }}
.s2b {{ --bg: #f3f6f1; --card: #fff; --ink: #10201a; --soft: #4b5c53; --pine: #0b3b2e; --on: #fff; --line: #d5ded3; font: 17px/1.6 Onest, system-ui, sans-serif; color: var(--ink); background: var(--bg) }}
@media (prefers-color-scheme: dark) {{ .s2b {{ --bg: #0a1511; --card: #13211b; --ink: #e4ebe3; --soft: #a9b9af; --pine: #c6f24e; --on: #14240a; --line: #293a32 }} }}
.s2b * {{ box-sizing: border-box }}
.s2b nav {{ display: flex; flex-wrap: wrap; gap: 4px; max-width: 1040px; margin: 0 auto; padding: 16px 20px 0 }}
.s2b nav a {{ padding: 10px 14px; border-radius: 12px; color: var(--soft); text-decoration: none; font-size: 15px }}
.s2b nav a[aria-current] {{ background: var(--pine); color: var(--on) }}
.s2b a:focus-visible {{ outline: 3px solid #7fa81c; outline-offset: 2px }}
.s2b article {{ max-width: 1040px; margin: 0 auto; padding: 24px 20px 56px }}
.s2b .js-off {{ display: none }}
.s2b header {{ max-width: 720px; padding: 16px 0 24px }}
.s2b .logo {{ display: block; width: 64px; height: 64px }}
.s2b h1 {{ font-size: clamp(30px, 6vw, 46px); line-height: 1.12; letter-spacing: -.02em; font-weight: 800; margin: 20px 0 14px; text-wrap: balance }}
.s2b .lead {{ font-size: 19px; color: var(--soft); margin: 0 }}
.s2b .go {{ display: flex; flex-wrap: wrap; gap: 10px; margin: 24px 0 0 }}
.s2b .go a {{ padding: 14px 24px; border-radius: 999px; border: 1px solid var(--pine); color: var(--pine); text-decoration: none; font-weight: 600 }}
.s2b .go .main {{ background: var(--pine); color: var(--on) }}
.s2b section {{ display: flex; flex-wrap: wrap; gap: 24px 48px; padding: 28px 0; border-top: 1px solid var(--line) }}
.s2b .text {{ flex: 1 1 380px; max-width: 680px; min-width: 0 }}
.s2b h2 {{ font-size: 24px; line-height: 1.25; font-weight: 700; margin: 0 0 12px; text-wrap: balance }}
.s2b ol, .s2b ul {{ margin: 0; padding-left: 24px }}
.s2b li {{ margin: 0 0 12px; padding-left: 4px }}
.s2b li::marker {{ color: var(--soft) }}
.s2b b {{ font-weight: 600 }}
.s2b code {{ font: .92em ui-monospace, monospace; background: var(--card); border: 1px solid var(--line); border-radius: 6px; padding: 1px 5px; white-space: nowrap }}
.s2b .shots {{ display: flex; flex-wrap: wrap; gap: 16px }}
.s2b figure {{ margin: 0; width: 200px; max-width: calc(50vw - 28px) }}
.s2b figure img {{ display: block; width: 100%; height: auto; border-radius: 20px; border: 1px solid var(--line) }}
.s2b figcaption {{ font-size: 14px; line-height: 1.4; color: var(--soft); margin-top: 8px }}
</style>
<nav aria-label="Language">{menu}</nav>
{"".join(out)}
<script>
(function () {{
  var box = document.currentScript.parentNode, pages = [].slice.call(box.querySelectorAll('article')), links = [].slice.call(box.querySelectorAll('nav a'));
  var known = pages.map(function (p) {{ return p.dataset.lang }});
  function show(lang) {{
    pages.forEach(function (p) {{ p.classList.toggle('js-off', p.dataset.lang !== lang) }});
    links.forEach(function (a) {{ a.dataset.to === lang ? a.setAttribute('aria-current', 'true') : a.removeAttribute('aria-current') }});
  }}
  function pick() {{
    var wanted = [location.hash.slice(1)].concat(navigator.languages || [navigator.language || 'en']);
    for (var i = 0; i < wanted.length; i++) {{ var l = String(wanted[i]).slice(0, 2).toLowerCase(); if (known.indexOf(l) >= 0) return l }}
    return 'en';
  }}
  show(pick());
  window.addEventListener('hashchange', function () {{ show(pick()) }});
}})();
</script>
</div>
<!-- SMS2BOT END -->
</body>
</html>
'''

docs = os.path.join(root, 'docs')
open(os.path.join(docs, 'index.html'), 'w', encoding='utf-8').write(page(lambda p: p))
for lang in langs:
    f = lambda k: fill(k, lang, lambda t: f'**{t}**')
    md = [f'# {f("title")}', ' · '.join(names[l] if l == lang else f'[{names[l]}](guide.{l}.md)' for l in langs), f('lead')]
    if repo: md.append(f'**[{f("download")}](https://github.com/{repo}/releases/latest)**')
    for name, n, tag, shots in sections:
        md += [f'## {f("h_" + name)}', '\n'.join(('%d. ' % i if tag == 'ol' else '- ') + f(f'{name}_{i}') for i in range(1, n + 1))]
        if shots: md.append(' '.join(f'<img src="img/{lang}-{s}.webp" alt="{f("shot_" + s)}" width="230">' for s in shots))
    open(os.path.join(docs, f'guide.{lang}.md'), 'w', encoding='utf-8').write('\n\n'.join(md) + '\n')
if os.environ.get('STANDALONE'):
    mime = dict(svg='image/svg+xml', webp='image/webp', woff2='font/woff2')
    def inline(p): return f'data:{mime[p.rsplit(".", 1)[1]]};base64,' + base64.b64encode(open(os.path.join(docs, p), 'rb').read()).decode()
    open(os.environ['STANDALONE'], 'w', encoding='utf-8').write(page(inline))
