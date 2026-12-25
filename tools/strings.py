"""Собирает res/values*/strings.xml из strings.tsv. Запуск: python3 tools/strings.py"""
import os, re
from xml.sax.saxutils import escape
root = os.path.join(os.path.dirname(__file__), '..')
langs = ['ru', 'en', 'de', 'es', 'it', 'pl', 'zh', 'ko']
plurals = {
 'apps': dict(ru=dict(one='%d приложение', few='%d приложения', many='%d приложений', other='%d приложения'), en=dict(one='%d app', other='%d apps'),
   de=dict(one='%d App', other='%d Apps'), es=dict(one='%d app', many='%d apps', other='%d apps'), it=dict(one='%d app', many='%d app', other='%d app'),
   pl=dict(one='%d aplikacja', few='%d aplikacje', many='%d aplikacji', other='%d aplikacji'), zh=dict(other='%d 个应用'), ko=dict(other='앱 %d개')),
 'queue': dict(ru=dict(one='В очереди %d сообщение.', few='В очереди %d сообщения.', many='В очереди %d сообщений.', other='В очереди %d сообщения.'),
   en=dict(one='%d message in the queue.', other='%d messages in the queue.'), de=dict(one='%d Nachricht in der Warteschlange.', other='%d Nachrichten in der Warteschlange.'),
   es=dict(one='%d mensaje en cola.', many='%d mensajes en cola.', other='%d mensajes en cola.'), it=dict(one='%d messaggio in coda.', many='%d messaggi in coda.', other='%d messaggi in coda.'),
   pl=dict(one='%d wiadomość w kolejce.', few='%d wiadomości w kolejce.', many='%d wiadomości w kolejce.', other='%d wiadomości w kolejce.'), zh=dict(other='队列中有 %d 条消息。'), ko=dict(other='대기 중인 메시지 %d개.')),
}
rows = [l.rstrip('\n').split('|') for l in open(os.path.join(root, 'tools/strings.tsv'), encoding='utf-8') if l.strip()]
def esc(s): return re.sub(r"^@", r"\\@", escape(s).replace("'", "\\'").replace('"', '\\"'))
for i, lang in enumerate(langs):
    out = ['<?xml version="1.0" encoding="utf-8"?>', '<!-- Файл создан скриптом tools/strings.py -->', '<resources>']
    for r in rows:
        assert len(r) == 9, (r[0], len(r))
        assert all(sorted(re.findall(r'%\d\$[ds]', c)) == sorted(re.findall(r'%\d\$[ds]', r[1])) for c in r[1:]), r[0]
        out.append(f'    <string name="{r[0]}">{esc(r[i + 1])}</string>')
    for name, p in plurals.items():
        out.append(f'    <plurals name="{name}">')
        out += [f'        <item quantity="{q}">{esc(t)}</item>' for q, t in p[lang].items()] + ['    </plurals>']
    d = os.path.join(root, 'app/src/main/res/values' + ('' if lang == 'en' else '-' + lang)); os.makedirs(d, exist_ok=True)
    open(os.path.join(d, 'strings.xml'), 'w', encoding='utf-8').write('\n'.join(out + ['</resources>', '']))
print(len(rows), 'строк,', len(langs), 'языков')
