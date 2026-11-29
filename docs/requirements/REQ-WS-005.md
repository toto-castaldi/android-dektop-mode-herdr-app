# REQ-WS-005 — Barra di stato

**State:** Active

In fondo alla parte principale di ogni finestra, sotto il terminale e a destra del pannello laterale (REQ-WS-004), una barra di stato informativa mostra la macchina dello spazio aperto nella finestra, il branch git della cartella corrente del pane in primo piano e il numero totale degli agenti di tutte le macchine collegate, lo stesso elenco della sezione Agents (REQ-AGT-001). Il branch si aggiorna quando cambiano il pane in primo piano o la sua cartella e non compare se quella cartella non è in un repository git o se il branch non si può leggere; il numero di agenti si aggiorna in tempo reale. La barra è solo informativa: non offre comandi e non cambia lo stato sul core. Senza uno spazio aperto la barra non compare.
