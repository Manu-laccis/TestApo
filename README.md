# TestApo — Basket Shot

Minigioco di basket per Android.

- **Come si gioca:** trascina all'indietro (come una fionda) e rilascia: i puntini mostrano dove andrà la palla. Canestro pulito (swish) = 2 punti, canestro con rimbalzo = 1. Hai 3 vite, ne perdi una a ogni tiro mancato.
- **Difficoltà:** dal quinto punto il tabellone si muove da un lato all'altro, sempre più veloce.
- **Record:** si salva sul telefono.
- **APK:** la build parte da GitHub Actions a ogni modifica (scheda *Actions*, artefatto `BasketShot-APK`). L'APK è firmato con la chiave di debug: se installi una build nuova sopra una vecchia firmata con un'altra chiave, disinstalla prima la vecchia.

La logica e la fisica stanno in `BasketModel.kt` (provata da test automatici), il disegno in `GameView.kt`.
