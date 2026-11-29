# Context and main flows

```mermaid
flowchart LR
  U[Utente<br/>monitor, tastiera, mouse] --> A[Herdr Desktop for Android<br/>Pixel in Desktop Mode]
  A -- SSH --> R[herdr-core remoto<br/>host Linux/macOS]
  A -- SSH --> L[herdr-core locale<br/>Linux Terminal di Android]
  R --> T1[terminali e agenti]
  L --> T2[terminali e agenti]
```

- L'app è un client: non esegue terminali. Ogni macchina configurata ha un core che tiene vivi terminali e agenti anche quando l'app è chiusa.
- L'app apre una connessione SSH per macchina e, su di essa, parla con l'API del core (dettagli in `integrations.md`).

## Flussi principali

1. **Aggiungere una macchina:** l'utente inserisce host, porta e utente, sceglie una chiave del Keystore o una password, conferma l'impronta della host key; l'app si collega e verifica la versione del core.
2. **Core assente o incompatibile:** l'app lo segnala e, dopo conferma, lo installa o aggiorna sulla macchina, poi si collega.
3. **Lavorare:** l'app mostra spazi e tab dal core; l'utente divide le tab in pane, ogni pane è collegato a un terminale del core e ne trasmette input e dimensioni.
4. **Seguire gli agenti:** l'app riceve dal core gli stati degli agenti e li mostra nella sezione Agents del pannello laterale; un agente senza pane si apre in peek.
5. **Chiudere e riaprire:** chiudere l'app non ferma i terminali; riaprendola, l'app ricostruisce spazi, tab e pane dallo stato del core.

## Finestre in Desktop Mode

- Ogni finestra è un'istanza di `MainActivity` in un task proprio (`FLAG_ACTIVITY_NEW_DOCUMENT | FLAG_ACTIVITY_MULTIPLE_TASK`), quindi una finestra separata, ridimensionabile e massimizzabile (REQ-DM-001).
- Pannello laterale (REQ-WS-004, `app/panel`): a sinistra di ogni finestra (`PanelFrame`), con la sezione Spaces sopra e Agents sotto, separate da un divisore trascinabile, e "+ Add machine" in fondo. Spaces (`SpacesSection`, raggruppamento in `SpaceGroups`) elenca tutte le macchine configurate nell'ordine salvato, ognuna con nome, stato e "+" (attivo solo con la macchina collegata e gli spazi letti), e sotto ogni macchina collegata i suoi spazi con il menu ⋮ (rinomina, sposta, chiudi, inviati al core di quella macchina). Selezionare uno spazio apre la sua macchina nella finestra con quello spazio selezionato; "+" crea lo spazio sul core e, alla risposta, lo seleziona. "+ Add machine" mostra la schermata delle macchine (aggiunta, modifica, rimozione, collegamento, chiave) al posto dello spazio; "Open" su una macchina o la selezione di uno spazio tornano allo spazio. Senza macchina aperta la finestra mostra la schermata delle macchine. "«" chiude il pannello, lasciando solo "»" che lo riapre, come Ctrl+Shift+A; trascinare il bordo destro ne regola la larghezza (da 200 a 480 dp, 280 all'inizio) e il divisore la quota di Spaces sull'altezza (dal 20% all'80%, 55% all'inizio), entrambi con il puntatore a doppia freccia (`PanelLayout`).
- Barra di stato (REQ-WS-005, `StatusBar` in `app/workspace`): in fondo alla parte principale della finestra, sotto il terminale e a destra del pannello laterale, solo con uno spazio aperto. Mostra il nome della macchina dello spazio, il branch git del pane in primo piano della tab selezionata (il pane con il focus, o il primo; letto con `machine.exec`, `integrations.md`, Spazi e tab) e il numero totale degli agenti, lo stesso della sezione Agents (gli agenti di tutte le macchine configurate, `StatusBarModel.agentCount`), aggiornato con gli eventi del core. È solo informativa: nessun comando e nessuna scrittura sul core.
- "New window", nella barra della finestra, apre un'altra finestra sulla stessa macchina e sullo spazio successivo a quello selezionato; macchina e spazio iniziali passano negli extra dell'intent (`WindowTarget`).
- Connessioni, sessioni e stato degli spazi stanno nell'`AppContainer` dell'applicazione e sono condivisi tra le finestre; ogni finestra tiene solo la propria selezione (macchina, spazio, tab) nello stato salvato.
- L'attività dichiara in `configChanges` dimensioni, layout, densità, display e tema: ridimensionare, massimizzare, spostare la finestra tra display o cambiare la densità non la ricrea, e Compose ridisegna il layout senza perdere stato né connessioni.
- **Fuori da Desktop Mode (REQ-DM-004):** una finestra è in Desktop Mode quando il suo display non è quello integrato (`Display.DEFAULT_DISPLAY`, lo schermo del telefono, che sul Pixel non esegue il desktop): Desktop Mode gira sul monitor esterno, un display con un altro id (`DesktopMode.isDesktop`). `MainActivity` ricalcola il criterio dal display della finestra all'avvio, a ogni cambio di configurazione e a ogni evento di `DisplayManager`, quindi anche quando lo scollegamento del monitor sposta la finestra sul telefono. Fuori da Desktop Mode `DesktopModeGate` mostra solo un messaggio opaco che prende tutti gli eventi del puntatore, e l'attività lascia passare solo Back; senza uscire dalla composizione l'interfaccia resta dietro il messaggio, senza focus né semantica, con la dimensione e la densità dell'ultimo layout in Desktop Mode, così i terminali non vengono né ridimensionati né chiusi e tornano come erano quando la finestra torna in Desktop Mode. Una finestra avviata sullo schermo del telefono non compone l'interfaccia (e quindi non si collega alle macchine) finché non arriva in Desktop Mode. I test strumentali aprono le finestre sul display integrato: il loro runner (`HerdrTestRunner`) tratta ogni finestra come in Desktop Mode, salvo `-e desktopModeGate real`.
