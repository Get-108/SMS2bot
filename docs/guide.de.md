# SMS2bot einrichten

[Русский](guide.ru.md) · [English](guide.en.md) · Deutsch · [Español](guide.es.md) · [Italiano](guide.it.md) · [Polski](guide.pl.md) · [中文](guide.zh.md) · [한국어](guide.ko.md)

SMS2bot leitet SMS, Anrufe, Chatnachrichten und E-Mails von einem Android-Telefon an Ihren eigenen Telegram-Bot weiter. Die App ist kostenlos und quelloffen. Die Einrichtung dauert etwa fünf Minuten.

**[App herunterladen](https://github.com/Get-108/SMS2bot/releases/latest)**

## 1. App installieren

1. Sie brauchen ein Telefon mit Android 8 oder neuer. Laden Sie die APK-Datei herunter und öffnen Sie sie.
2. Falls Android fragt, erlauben Sie die Installation aus dieser Quelle.
3. Play Protect warnt eventuell, dass die App auf SMS zugreift. Das stimmt: Ohne Zugriff könnte sie sie nicht weiterleiten.

## 2. Bot erstellen

1. Öffnen Sie in Telegram @BotFather und senden Sie /newbot.
2. Wählen Sie Namen und Benutzernamen des Bots. Der Benutzername muss auf „bot“ enden.
3. Kopieren Sie das Token, eine lange Zeichenfolge wie 123456789:AAE… Halten Sie es geheim: Es gewährt vollen Zugriff auf den Bot.

## 3. Bot verbinden

1. Öffnen Sie in der App **Bot**, fügen Sie das Token ein und tippen Sie auf **Prüfen und speichern**.
2. Tippen Sie auf **Bot öffnen** und in Telegram auf die Starttaste. Kehren Sie zur App zurück: Sie erkennt Sie am Einmalcode im Link.
3. Tippen Sie auf **Verbindung testen**. Der Bot sendet eine Testnachricht.
4. Für eine Gruppe tippen Sie auf **Gruppe auswählen**. SMS-Antworten und PIN-geschützte Codes funktionieren nur im privaten Chat.

<img src="img/de-bot.webp" alt="Bot verbinden" width="230">

## 4. Auswählen, was weitergeleitet wird

1. Tippen Sie auf der Startseite auf **Auswählen**. Es öffnet sich **Was soll dieses Telefon tun?**. Diese Liste erscheint bei jedem Einschalten und merkt sich Ihre Auswahl.
2. Schalten Sie SMS und Anrufe ein und wählen Sie Messenger, E-Mail und andere Apps aus.
3. **Telefonstatus** meldet Akku, Ladegerät, Neustarts und SIM-Wechsel. **Tägliches Lebenszeichen** bestätigt einmal am Tag, dass das Telefon erreichbar ist.
4. Tippen Sie auf **Weiterleitung einschalten**.

<img src="img/de-launch.webp" alt="Funktionen auswählen" width="230"> <img src="img/de-apps.webp" alt="Apps auswählen" width="230">

## 5. Berechtigungen erteilen

- Die App fragt nur nach dem, was die gewählten Funktionen brauchen. Für Messenger und E-Mail ist der Benachrichtigungszugriff nötig, denn der Text stammt daraus.
- Android lässt die Freigabe nicht zu? Öffnen Sie die App-Info, tippen Sie oben auf ⋮ und wählen Sie „Eingeschränkte Einstellungen zulassen“. Die Option erscheint nach dem ersten Fehlversuch.
- Tippen Sie auf **Einschränkung aufheben**, sonst kommen Nachrichten nachts verspätet an. Auf Telefonen von Xiaomi, Huawei, Honor, Oppo und Vivo aktivieren Sie zusätzlich den Autostart.

<img src="img/de-home.webp" alt="Startseite" width="230">

## Aus Telegram auf SMS antworten

- Schalten Sie unter **Bot** die Option **Aus Telegram auf SMS antworten** ein.
- Antworten Sie in Telegram auf die Meldung zu einer SMS oder einem Anruf. Das Telefon sendet Ihren Text an diese Person, und der Bot meldet, ob die SMS verschickt wurde.
- SMS gehen von Ihrer Nummer zu Ihrem Tarif raus. Befehle nimmt der Bot nur von Ihnen an, allen anderen antwortet er nicht.

## PIN und Schutz von Codes

- Aktivieren Sie **PIN** für den Fall, dass jemand in Ihr Telegram gelangt. Ohne PIN sendet der Bot keine SMS. Die Ziffern geben Sie über Tasten ein, sie bleiben nicht im Chat.
- Wählen Sie unter **Quellen** die Option **Nach PIN-Eingabe anzeigen**. Nachrichten mit Codes kommen ohne Text an; er ist nach der PIN-Eingabe zwei Minuten sichtbar.
- Nach fünf Fehlversuchen wird alles gesperrt. Aufheben lässt sich das nur am Telefon mit **Entsperren**.

## Mehrere Telefone, ein Bot

- Installieren Sie die App auf jedem Telefon, geben Sie dasselbe Token ein und verbinden Sie den Chat.
- Legen Sie unter **Bot** den **Name des Telefons** fest, zum Beispiel „Büro“. Nachrichten erhalten das Schlagwort #Büro: Tippen Sie darauf, um nur Nachrichten dieses Telefons zu sehen.
- Sind SMS-Antworten aktiv, zeigt das Bot-Menü /phone1, /phone2 usw.: Diese Befehle melden den Status des jeweiligen Telefons.

## Wenn Ihr Telegram gekapert wurde

1. Tippen Sie am Telefon sofort auf **Pausieren**: Neue Nachrichten gehen dann nicht mehr raus.
2. Stellen Sie den Zugang zum Konto wieder her und beenden Sie fremde Sitzungen in den Telegram-Einstellungen.
3. Widerrufen Sie das alte Token in @BotFather mit /revoke und geben Sie das neue in der App ein. Ändern Sie die PIN.

## Wenn etwas nicht ankommt

- Öffnen Sie **Verlauf**: Dort steht, was gesendet wurde, was wartet und warum etwas fehlschlug.
- Nichts von einem Messenger oder der E-Mail. Prüfen Sie, ob das Telefon eine Benachrichtigung mit Text anzeigt. Stumme Chats und verborgenen Text sieht die App nicht. Anhänge werden nicht weitergeleitet.
- Keine Verbindung zu Telegram. Falls Ihr Netz es blockiert, nutzen Sie ein VPN oder öffnen Sie unter **Bot** **Telegram nicht erreichbar?** und geben Sie einen Proxy ein.
- Ein Code kam spät oder ist verborgen. So schützt Android Codes vor Diebstahl. Android 15 und neuer verbirgt sie in Benachrichtigungen vor fremden Apps, Android 17 hält einen Teil der Code-SMS drei Stunden zurück: solche, die an eine Website oder App gebunden sind. Auf dem Telefon selbst sehen Sie den Code sofort.

## Was mit Ihren Daten geschieht

- Die App hat keinen eigenen Server, keine Werbung und keine Statistik. Nachrichten gehen vom Telefon direkt an Telegram oder über Ihren eigenen Proxy oder Server. Bot-Chats in Telegram sind nicht Ende-zu-Ende-verschlüsselt.
- Nach dem Senden wird der Text vom Telefon gelöscht. Verborgene Codes bleiben bis zu zwei Tage verschlüsselt gespeichert, Verlaufseinträge eine Woche. Mit der Deinstallation verschwinden alle Daten der App.
- Installieren Sie die App nur auf eigenen Telefonen oder mit Zustimmung des Besitzers. Solange die Weiterleitung aktiv ist, bleibt eine dauerhafte Benachrichtigung sichtbar.
