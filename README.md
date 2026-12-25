# SMS2bot

English · [Русский](README.ru.md)

An Android app (8.0+) that forwards SMS, calls, messenger notifications and emails to **your own** Telegram bot. Free, open source, MIT license.

**Setup guide:** [English](https://get-108.github.io/SMS2bot/#en) · [Deutsch](https://get-108.github.io/SMS2bot/#de) · [Español](https://get-108.github.io/SMS2bot/#es) · [Italiano](https://get-108.github.io/SMS2bot/#it) · [Polski](https://get-108.github.io/SMS2bot/#pl) · [Русский](https://get-108.github.io/SMS2bot/#ru) · [中文](https://get-108.github.io/SMS2bot/#zh) · [한국어](https://get-108.github.io/SMS2bot/#ko)

<img src="docs/img/en-home.webp" alt="Home screen" width="230"> <img src="docs/img/en-launch.webp" alt="Choosing features" width="230"> <img src="docs/img/en-apps.webp" alt="Choosing apps" width="230">

**[Download the latest APK](https://github.com/Get-108/SMS2bot/releases/latest)**

## Features

- SMS, calls, and notifications from any app you select: messengers, social networks, email
- Phone status (battery, charger, restart, SIM changes) and a daily check-in
- Reply to a text or a call from Telegram; the phone sends the SMS
- Several phones with one bot, each with its own name and hashtag
- Optional PIN entered with inline buttons; codes can stay hidden until you enter it
- Offline queue that keeps the order of messages
- Eight languages, light and dark themes, phone and tablet layouts

## Privacy and security

- No server, ads or analytics. Data goes only to `api.telegram.org`, or to the proxy or Bot API address you set.
- The bot answers only its owner, who is paired by a one-time code. Everyone else is silently ignored.
- Texts are erased from the phone after sending. The bot token is encrypted with a key from the Android Keystore.
- An SMS reply can go only to someone who texted or called in the last 30 days, and a command never runs twice.
- A permanent notification is shown while forwarding is on. Install the app only on your own phones or with the owner's consent.
- Telegram bot chats are not end-to-end encrypted. The PIN does not protect against someone who has the bot token: revoke it in @BotFather if your account is hijacked.

## Build

    ./gradlew testDebugUnitTest assembleDebug

JDK 17+ and Android SDK 35 are required. For a signed release, create your own key and a `keystore.properties` file with `storeFile`, `storePassword`, `keyAlias` and `keyPassword`, then run `./gradlew assembleRelease`.

UI texts live in `tools/strings.tsv` and the guide in `tools/guide.tsv`; `tools/strings.py` and `tools/guide.py` generate the files. Code structure and security rules are described in the [Russian README](README.ru.md).

## License

Author: [Get108](https://github.com/Get-108). License: [MIT](LICENSE). The Onest font is licensed under the [SIL Open Font License 1.1](licenses/Onest-OFL.txt). SMS2bot is not affiliated with Telegram or the other services mentioned.
