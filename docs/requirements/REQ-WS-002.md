# REQ-WS-002 — Pane e terminali

**State:** Active

Una tab si divide in pane, in orizzontale e in verticale, con divisori trascinabili. Ogni pane mostra un terminale interattivo del core: output a colori e Unicode, input da tastiera, ridimensionamento propagato al programma, scrollback. L'utente apre e chiude pane e sposta il focus tra di essi. Quando il programma di un terminale termina sul core (per esempio un agente che finisce ed esce), il suo pane si chiude da solo; se era l'ultimo pane della tab si chiude la tab, mentre lo spazio resta anche se non ha più tab.
