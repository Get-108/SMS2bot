# How to set up SMS2bot

[Русский](guide.ru.md) · English · [Deutsch](guide.de.md) · [Español](guide.es.md) · [Italiano](guide.it.md) · [Polski](guide.pl.md) · [中文](guide.zh.md) · [한국어](guide.ko.md)

SMS2bot forwards texts, calls, chat messages and emails from an Android phone to your own Telegram bot. It’s free and open source. Setup takes about five minutes.

**[Download the app](https://github.com/Get-108/SMS2bot/releases/latest)**

## 1. Install the app

1. You need a phone with Android 8 or later. Download the APK file and open it.
2. If Android asks, allow installation from this source.
3. Play Protect may warn that the app can access SMS. That’s true: without access it couldn’t forward them.

## 2. Create a bot

1. In Telegram, open @BotFather and send /newbot.
2. Choose a name and a username for the bot. The username must end in “bot”.
3. Copy the token, a long string like 123456789:AAE… Keep it secret: it gives full access to the bot.

## 3. Connect the bot

1. In the app, open **Bot**, paste the token and tap **Check and save**.
2. Tap **Open bot**, then the start button in Telegram. Go back to the app: it recognizes you by a one-time code in the link.
3. Tap **Test connection**. The bot will send you a test message.
4. To get messages in a group, tap **Choose a group**. SMS replies and PIN-protected codes work only in a private chat.

<img src="img/en-bot.webp" alt="Connecting the bot" width="230">

## 4. Choose what to forward

1. On the home screen, tap **Choose** to open **What to turn on for this phone**. This list appears every time you turn forwarding on and remembers your last choice.
2. Turn on SMS and calls, and select messengers, email and other apps.
3. **Phone status** reports on battery, charger, restarts and SIM changes. **Daily check-in** confirms once a day that the phone is online.
4. Tap **Turn on forwarding**.

<img src="img/en-launch.webp" alt="Choosing features" width="230"> <img src="img/en-apps.webp" alt="Choosing apps" width="230">

## 5. Grant permissions

- The app asks only for what the chosen features need. Messengers and email require notification access, because the text is taken from notifications.
- Android won’t let you turn it on? Open app info, tap ⋮ at the top and choose “Allow restricted settings”. The option appears after the first failed attempt.
- Tap **Remove restriction**, otherwise messages will be late at night. On Xiaomi, Huawei, Honor, Oppo and Vivo phones, also enable autostart for the app.

<img src="img/en-home.webp" alt="Home screen" width="230">

## Replying to SMS from Telegram

- In **Bot**, turn on **Reply to SMS from Telegram**.
- In Telegram, reply to the message about a text or call. The phone sends your text to that person, and the bot reports whether it went out.
- Texts go out from your number at your carrier’s rates. Only you can give commands; the bot never answers anyone else.

## PIN and code protection

- Turn on **PIN** in case someone gets into your Telegram. Without it the bot won’t send texts. You enter digits with buttons, so they don’t stay in the chat.
- In **Sources**, choose **Show after PIN entry**. Messages with codes arrive without the text, which opens for two minutes after you enter the PIN.
- After five wrong attempts everything locks. You can unlock it only on the phone with **Unlock**.

## Several phones, one bot

- Install the app on each phone, enter the same token and connect the chat.
- In **Bot**, set **Phone name**, for example “Home”. Messages get the tag #Home: tap it to see messages from that phone only.
- When SMS replies are on, the bot menu shows /phone1, /phone2 and so on: these commands report each phone’s status.

## If your Telegram is hijacked

1. Tap **Pause** on the phone at once: new messages will stop going out.
2. Regain access to your account and end other sessions in Telegram settings.
3. Revoke the old token in @BotFather with /revoke and enter the new one in the app. Change the PIN.

## If something doesn’t arrive

- Open **Log**: it shows what was sent, what is waiting and why something failed.
- Nothing from a messenger or email. Make sure the phone shows a notification with the text. The app can’t see muted chats or hidden text. Attachments aren’t forwarded.
- No connection to Telegram. If your network blocks it, use a VPN, or in **Bot** open **Can’t reach Telegram?** and enter a proxy.
- A code came late or is hidden. This is how Android protects codes from theft. Android 15 and later hides them in notifications from third-party apps, and Android 17 holds back some code texts, those tied to a website or app, for three hours. You can still see the code on the phone at once.

## What happens to your data

- The app has no server of its own, no ads and no analytics. Messages go from the phone straight to Telegram, or through your own proxy or server if you set one. Telegram bot chats aren’t end-to-end encrypted.
- The text is erased from the phone after sending. Hidden codes are kept encrypted for up to two days, log entries for a week. Uninstall the app and its data is gone.
- Install the app only on your own phones or with the owner’s consent. While forwarding is on, a permanent notification stays visible.
