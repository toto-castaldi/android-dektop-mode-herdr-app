# Release acceptance — v0.2.0

La versione si può chiudere solo quando, sul dispositivo di riferimento (Pixel 11 Pro) in Desktop Mode con monitor esterno, tastiera e mouse, collegato a un herdr-core reale:

- in un pane con Claude Code la riga di stato (per esempio `⏵⏵ bypass permissions on`) e gli indicatori di avanzamento mostrano i simboli veri, senza riquadri vuoti;
- una tab senza nome con un agente mostra il nome dell'agente e il suo stato, che cambia quando l'agente passa da Working a Blocked, Done o Idle; una tab con un nome dato dall'utente mostra quel nome;
- con il dispositivo in italiano, tutta l'interfaccia dell'app è in inglese;
- il pannello laterale mostra gli spazi di più macchine e i loro agenti; si chiude e si riapre dalla sua icona, larghezza e divisione tra Spaces e Agents si regolano trascinando e restano dopo un riavvio, e Settings apre la finestra delle impostazioni con la sezione Machines, da cui si aggiungono, modificano e rimuovono le macchine;
- i criteri di v0.1.0 continuano a valere (nessuna regressione nelle prove end-to-end di collegamento, spazi, tab, pane e agenti).
