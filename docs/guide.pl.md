# Jak skonfigurować SMS2bot

[Русский](guide.ru.md) · [English](guide.en.md) · [Deutsch](guide.de.md) · [Español](guide.es.md) · [Italiano](guide.it.md) · Polski · [中文](guide.zh.md) · [한국어](guide.ko.md)

SMS2bot przekazuje SMS-y, połączenia, wiadomości z komunikatorów i e-maile z telefonu z Androidem do Twojego bota na Telegramie. Aplikacja jest bezpłatna i ma otwarty kod. Konfiguracja zajmuje około pięciu minut.

**[Pobierz aplikację](https://github.com/Get-108/SMS2bot/releases/latest)**

## 1. Zainstaluj aplikację

1. Potrzebny jest telefon z Androidem 8 lub nowszym. Pobierz plik APK i otwórz go.
2. Jeśli Android zapyta, zezwól na instalację z tego źródła.
3. Play Protect może ostrzec, że aplikacja ma dostęp do SMS-ów. To prawda: bez niego nie mogłaby ich przekazywać.

## 2. Utwórz bota

1. W Telegramie otwórz @BotFather i wyślij /newbot.
2. Wybierz nazwę i nazwę użytkownika bota. Nazwa użytkownika musi kończyć się na „bot”.
3. Skopiuj token — długi ciąg w postaci 123456789:AAE… Nikomu go nie pokazuj: daje pełny dostęp do bota.

## 3. Połącz bota

1. W aplikacji otwórz **Bot**, wklej token i dotknij **Sprawdź i zapisz**.
2. Dotknij **Otwórz bota**, a w Telegramie przycisku startu. Wróć do aplikacji: rozpozna Cię po jednorazowym kodzie w linku.
3. Dotknij **Sprawdź połączenie**. Bot przyśle wiadomość testową.
4. Aby otrzymywać wiadomości w grupie, dotknij **Wybierz grupę**. Odpowiedzi SMS-em i kody chronione PIN-em działają tylko na czacie prywatnym.

<img src="img/pl-bot.webp" alt="Łączenie bota" width="230">

## 4. Wybierz, co przekazywać

1. Na ekranie głównym dotknij **Wybierz**, aby otworzyć **Co włączyć na tym telefonie**. Lista pojawia się przy każdym włączeniu i pamięta ostatni wybór.
2. Włącz SMS-y i połączenia, zaznacz komunikatory, pocztę i inne aplikacje.
3. **Stan telefonu** informuje o baterii, ładowarce, ponownym uruchomieniu i zmianie karty SIM. **Codzienny sygnał** raz dziennie potwierdza, że telefon działa.
4. Dotknij **Włącz przekazywanie**.

<img src="img/pl-launch.webp" alt="Wybór funkcji" width="230"> <img src="img/pl-apps.webp" alt="Wybór aplikacji" width="230">

## 5. Nadaj uprawnienia

- Aplikacja prosi tylko o to, czego wymagają wybrane funkcje. Komunikatory i poczta wymagają dostępu do powiadomień, bo stamtąd pochodzi treść.
- Android nie pozwala włączyć dostępu? Otwórz informacje o aplikacji, dotknij ⋮ u góry i zezwól na ustawienia z ograniczonym dostępem. Opcja pojawia się po pierwszej nieudanej próbie.
- Dotknij **Wyłącz ograniczenie**, inaczej nocą wiadomości będą się spóźniać. W telefonach Xiaomi, Huawei, Honor, Oppo i Vivo włącz też autostart aplikacji.

<img src="img/pl-home.webp" alt="Ekran główny" width="230">

## Odpowiadanie na SMS-y z Telegrama

- W sekcji **Bot** włącz **Odpowiadaj na SMS-y z Telegrama**.
- W Telegramie odpowiedz na wiadomość o SMS-ie lub połączeniu. Telefon wyśle Twój tekst do tej osoby, a bot poinformuje, czy SMS został wysłany.
- SMS-y są wysyłane z Twojego numeru według Twojej taryfy. Polecenia przyjmowane są tylko od Ciebie, innym bot nie odpowiada.

## PIN i ochrona kodów

- Włącz **Kod PIN** na wypadek, gdyby ktoś wszedł na Twój Telegram. Bez niego bot nie wyśle SMS-a. Cyfry wpisuje się przyciskami, więc nie zostają na czacie.
- W sekcji **Źródła** wybierz **Pokazuj po wpisaniu PIN-u**. Wiadomości z kodami przyjdą bez treści, która otworzy się na dwie minuty po wpisaniu PIN-u.
- Po pięciu błędach wszystko się blokuje. Odblokować można tylko na telefonie przyciskiem **Odblokuj**.

## Kilka telefonów, jeden bot

- Zainstaluj aplikację na każdym telefonie, wpisz ten sam token i połącz czat.
- W sekcji **Bot** ustaw **Nazwa telefonu**, na przykład „Dom”. Wiadomości dostaną znacznik #Dom: dotknij go, aby zobaczyć wiadomości tylko z tego telefonu.
- Gdy odpowiedzi SMS-em są włączone, w menu bota pojawią się /phone1, /phone2 itd.: te polecenia pokazują stan telefonów.

## Gdy ktoś przejmie Twój Telegram

1. Od razu dotknij **Wstrzymaj** na telefonie: nowe wiadomości przestaną być wysyłane.
2. Odzyskaj dostęp do konta i zakończ obce sesje w ustawieniach Telegrama.
3. Unieważnij stary token w @BotFather poleceniem /revoke i wpisz nowy w aplikacji. Zmień PIN.

## Jeśli coś nie dociera

- Otwórz **Dziennik**: widać tam, co wysłano, co czeka i dlaczego coś nie wyszło.
- Brak wiadomości z komunikatora lub poczty. Sprawdź, czy telefon pokazuje powiadomienie z treścią. Aplikacja nie widzi wyciszonych czatów ani ukrytej treści. Załączniki nie są przekazywane.
- Brak połączenia z Telegramem. Jeśli sieć go blokuje, użyj VPN lub w sekcji **Bot** otwórz **Telegram nie działa?** i podaj proxy.
- Kod dotarł późno lub jest ukryty. Tak Android chroni kody przed kradzieżą. Android 15 i nowsze ukrywają je w powiadomieniach przed innymi aplikacjami, a Android 17 wstrzymuje na trzy godziny część SMS-ów z kodami: te powiązane ze stroną lub aplikacją. Na samym telefonie kod widać od razu.

## Co dzieje się z Twoimi danymi

- Aplikacja nie ma własnego serwera, reklam ani statystyk. Wiadomości trafiają z telefonu prosto do Telegrama lub przez Twoje proxy albo serwer. Czaty z botami w Telegramie nie są szyfrowane end-to-end.
- Po wysłaniu treść jest usuwana z telefonu. Ukryte kody są przechowywane w postaci zaszyfrowanej do dwóch dni, wpisy dziennika przez tydzień. Odinstalowanie aplikacji usuwa jej dane.
- Instaluj aplikację tylko na swoich telefonach lub za zgodą właściciela. Gdy przekazywanie jest włączone, widoczne jest stałe powiadomienie.
