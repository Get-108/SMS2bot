# Come configurare SMS2bot

[Русский](guide.ru.md) · [English](guide.en.md) · [Deutsch](guide.de.md) · [Español](guide.es.md) · Italiano · [Polski](guide.pl.md) · [中文](guide.zh.md) · [한국어](guide.ko.md)

SMS2bot inoltra SMS, chiamate, messaggi delle chat ed email da un telefono Android al tuo bot Telegram. È gratuita e open source. La configurazione richiede circa cinque minuti.

**[Scarica l’app](https://github.com/Get-108/SMS2bot/releases/latest)**

## 1. Installa l’app

1. Serve un telefono con Android 8 o successivo. Scarica il file APK e aprilo.
2. Se Android lo chiede, consenti l’installazione da questa origine.
3. Play Protect potrebbe avvisare che l’app accede agli SMS. È vero: senza accesso non potrebbe inoltrarli.

## 2. Crea un bot

1. Su Telegram apri @BotFather e invia /newbot.
2. Scegli nome e username del bot. Lo username deve finire con «bot».
3. Copia il token, una lunga stringa come 123456789:AAE… Tienilo segreto: dà pieno accesso al bot.

## 3. Collega il bot

1. Nell’app apri **Bot**, incolla il token e tocca **Verifica e salva**.
2. Tocca **Apri bot** e poi il pulsante di avvio in Telegram. Torna all’app: ti riconosce da un codice monouso nel link.
3. Tocca **Prova connessione**. Il bot ti invierà un messaggio di prova.
4. Per riceverli in un gruppo tocca **Scegli un gruppo**. Le risposte agli SMS e i codici con PIN funzionano solo nella chat privata.

<img src="img/it-bot.webp" alt="Collegamento del bot" width="230">

## 4. Scegli cosa inoltrare

1. Nella schermata iniziale tocca **Scegli** per aprire **Cosa attivare su questo telefono**. L’elenco compare a ogni attivazione e ricorda l’ultima scelta.
2. Attiva SMS e chiamate e seleziona le app di messaggistica, email e altro.
3. **Stato del telefono** segnala batteria, caricatore, riavvii e cambi di SIM. **Segnale quotidiano** conferma una volta al giorno che il telefono è online.
4. Tocca **Attiva inoltro**.

<img src="img/it-launch.webp" alt="Scelta delle funzioni" width="230"> <img src="img/it-apps.webp" alt="Scelta delle app" width="230">

## 5. Concedi le autorizzazioni

- L’app chiede solo ciò che serve alle funzioni scelte. Per chat ed email serve l’accesso alle notifiche, da cui viene letto il testo.
- Android non ti permette di attivarlo? Apri le informazioni sull’app, tocca ⋮ in alto e scegli «Consenti impostazioni con limitazioni». L’opzione compare dopo il primo tentativo fallito.
- Tocca **Rimuovi limitazione**, altrimenti di notte i messaggi arriveranno in ritardo. Sui telefoni Xiaomi, Huawei, Honor, Oppo e Vivo attiva anche l’avvio automatico.

<img src="img/it-home.webp" alt="Schermata iniziale" width="230">

## Rispondere agli SMS da Telegram

- In **Bot** attiva **Rispondi agli SMS da Telegram**.
- Su Telegram rispondi al messaggio relativo a un SMS o a una chiamata. Il telefono invia il testo a quella persona e il bot ti dice se è partito.
- Gli SMS partono dal tuo numero e con la tua tariffa. Solo tu puoi dare comandi; il bot non risponde a nessun altro.

## PIN e protezione dei codici

- Attiva **PIN** nel caso qualcuno entri nel tuo Telegram. Senza, il bot non invia SMS. Le cifre si digitano con i pulsanti e non restano nella chat.
- In **Origini** scegli **Mostra con PIN**. I messaggi con codici arrivano senza testo, che si apre per due minuti dopo il PIN.
- Dopo cinque errori tutto si blocca. Si sblocca solo sul telefono con **Sblocca**.

## Più telefoni, un bot

- Installa l’app su ogni telefono, inserisci lo stesso token e collega la chat.
- In **Bot** imposta **Nome del telefono**, ad esempio «Casa». I messaggi avranno il tag #Casa: toccalo per vedere solo quelli di quel telefono.
- Con le risposte agli SMS attive, il menu del bot mostra /phone1, /phone2 e così via: questi comandi riportano lo stato di ogni telefono.

## Se ti rubano l’account Telegram

1. Tocca subito **Sospendi** sul telefono: i nuovi messaggi non partiranno più.
2. Recupera l’accesso all’account e chiudi le altre sessioni nelle impostazioni di Telegram.
3. Revoca il vecchio token in @BotFather con /revoke e inserisci quello nuovo nell’app. Cambia il PIN.

## Se qualcosa non arriva

- Apri **Registro**: mostra cosa è stato inviato, cosa è in attesa e perché qualcosa non è partito.
- Non arriva nulla da chat o email. Controlla che il telefono mostri una notifica con il testo. L’app non vede chat silenziate o testo nascosto. Gli allegati non vengono inoltrati.
- Nessuna connessione a Telegram. Se la rete lo blocca, usa una VPN oppure in **Bot** apri **Telegram non raggiungibile?** e inserisci un proxy.
- Un codice è arrivato tardi o è nascosto. Così Android protegge i codici dal furto. Android 15 e successivi li nascondono alle altre app nelle notifiche; Android 17 trattiene per tre ore alcuni SMS con codici, quelli legati a un sito o a un’app. Sul telefono il codice si vede subito.

## Cosa succede ai tuoi dati

- L’app non ha un proprio server, pubblicità o statistiche. I messaggi vanno dal telefono direttamente a Telegram, o tramite il tuo proxy o server se impostato. Le chat con i bot di Telegram non sono cifrate end-to-end.
- Il testo viene cancellato dal telefono dopo l’invio. I codici nascosti restano cifrati fino a due giorni, le voci del registro una settimana. Disinstallando l’app si cancellano i suoi dati.
- Installa l’app solo sui tuoi telefoni o con il consenso del proprietario. Quando l’inoltro è attivo resta visibile una notifica permanente.
