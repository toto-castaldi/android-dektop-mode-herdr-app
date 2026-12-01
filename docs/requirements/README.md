# Requirements — Herdr Desktop for Android

**Target version:** v0.2.0

**State:** baseline

Il *cosa* del progetto, un file per requisito (`docs/process/docs.md` §1). Il *come* è in `docs/design/`. Ogni cambio di scope o di comportamento si registra qui prima di aggiornare backlog e implementazione (`docs/PROCESS.md` §3, `docs/process/docs.md`). L'elenco dei requisiti si ottiene con `python3 .agents/tools/backlog.py docs`; leggere solo i file necessari.

| File | Contenuto |
| --- | --- |
| `README.md` | obiettivo, attori, scope della versione aperta, aree dei requisiti |
| `glossary.md` | termini usati in requisiti, backlog e codice |
| `acceptance.md` | accettazione di rilascio della versione aperta |
| `REQ-<AREA>-NNN.md` | un requisito; copiare `_TEMPLATE.md` |

## Goal

[Herdr](https://herdr.dev/) è un'app open source per far lavorare agenti di coding in terminali che restano in esecuzione su `herdr-core`, un piccolo server sulla macchina dell'utente. Su desktop l'app Herdr offre spazi, tab, pane e una sidebar degli agenti; su Android esiste solo un client mobile pensato per il telefono.

Herdr Desktop for Android porta l'esperienza dell'app desktop su Android in Desktop Mode: un telefono collegato a monitor, tastiera e mouse diventa una postazione completa per lavorare con gli agenti, su core remoti via SSH o sul core locale nel Linux Terminal di Android. È un'app nativa indipendente, open source (Apache-2.0).

## Actors

- **Utente:** sviluppatore che usa agenti di coding con Herdr. Configura le macchine e le chiavi, lavora nei terminali e risponde agli agenti dall'app.
- **herdr-core:** il runtime Herdr su una macchina remota o nel Linux Terminal del dispositivo. Esegue terminali e agenti ed espone l'API usata dall'app.
- **Agente:** programma in un terminale del core (ad esempio Claude Code) che riporta il proprio stato e può avviare altri agenti (worker).

## Scope

La v0.2.0 rifinisce l'uso quotidiano emerso dal dogfooding di v0.1.0 sul Pixel 11 Pro; le capacità già rilasciate sono descritte dai requisiti.

### In scope for v0.2.0

- Simboli Unicode usati dagli agenti di coding disegnati correttamente nel terminale (REQ-WS-002).
- Tab senza nome che mostrano il nome e lo stato dell'agente o del terminale del pane attivo (REQ-WS-001).
- Adozione della versione 4.5.1 del template di processo.
- Interfaccia in inglese con risorse localizzabili, lingua bloccata sull'inglese (REQ-NFR-005).
- Pannello laterale a sinistra con gli spazi di tutte le macchine sopra, un cerchio verde o grigio per la connessione di ogni macchina, e gli agenti sotto, chiudibile, con larghezza e divisione regolabili e il comando Settings, che apre la finestra delle impostazioni con la sezione Machines (REQ-WS-004).
- Barra di stato in fondo alla parte principale con macchina corrente, branch git del pane in primo piano e numero totale di agenti (REQ-WS-005).
- Messaggio bloccante quando una finestra dell'app è fuori da Desktop Mode, ad esempio sullo schermo del telefono (REQ-DM-004).
- Una sola finestra dell'app, senza il comando New window (REQ-DM-001).
- Messaggio al centro della finestra quando nessuno spazio è aperto, con la scorciatoia per crearne uno (REQ-WS-001).
- Alt+Su e Alt+Giù come scorciatoie dell'app per passare all'agente precedente o successivo della sidebar, come nell'app desktop Herdr (REQ-AGT-001, REQ-DM-002).
- Evidenziazione nel pannello laterale dello spazio mostrato insieme all'agente del pane con il focus o del peek; senza agente solo lo spazio (REQ-WS-004).
- Puntatore a doppia freccia sui divisori dei pane, su e giù o sinistra e destra secondo la direzione del ridimensionamento (REQ-DM-003).
- Chiusura di spazi, tab e pane senza conferma, salvo l'opzione di conferma delle chiusure abilitata nella sezione General delle impostazioni (REQ-WS-001, REQ-WS-004).
- Apertura nel browser predefinito, con Ctrl+click, dei link stampati nel terminale: hyperlink OSC 8 e URL http/https nel testo (REQ-DM-003).
- Chiusura automatica di uno spazio quando si chiude la sua ultima tab, a mano o per la fine del suo ultimo terminale (REQ-WS-001, REQ-WS-002).
- Barra in alto con le sole tab dello spazio e pulsante Shortcuts spostato a destra nella barra di stato (REQ-WS-001, REQ-WS-005).
- Sezione Agents con gli agenti raggruppati per stato (Needs you, Done, Working, Idle) e righe con icona del programma, nome, titolo del terminale, macchina, tempo e simbolo dello stato, come nell'app desktop Herdr (REQ-AGT-001).
- Freccia accanto a ogni macchina della sezione Spaces per espanderne o comprimerne gli spazi, con lo stato ricordato tra un avvio e l'altro (REQ-WS-004).
- Macchina "This device" opzionale, mostrata solo con l'opzione "Use this device" abilitata nella sezione Machines delle impostazioni (REQ-CONN-002).

### Out of scope for v0.2.0

Do not introduce these without first updating the requirements and the backlog:

- Mod e pannelli delle mod dell'app desktop (QuickJS).
- Pubblicazione: Play Store, F-Droid, firma di release per la distribuzione.
- Uso touch sullo schermo del telefono senza Desktop Mode.
- Esecuzione di herdr-core dentro l'app stessa, al di fuori del Linux Terminal.
- Account, sincronizzazione o server intermedi.

## Areas

Functional requirement IDs: `REQ-<AREA>-NNN`; non-functional: `REQ-NFR-NNN`. Areas used in this project:

| Area | Meaning |
| ---- | ------- |
| `CONN` | macchine, collegamento ai core, installazione e aggiornamento del core |
| `WS` | spazi, tab, pane e terminali |
| `AGT` | agenti: sidebar, stati, peek, comandi all'app |
| `DM` | Desktop Mode: finestre, display, tastiera, mouse |
| `NFR` | non-functional requirements |
