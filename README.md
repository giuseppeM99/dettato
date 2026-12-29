# Dettato
Dettatura locale in real time.

Questo modello non ha senso di essere così buono in queste dimensioni.
Meritava un'app per la dettatura altrettanto piccola.
Ecco quindi un'app, piccola, semplice, cacata, fà il suo dovere e nulla più come questo leggimi.

A voi

—

<p align="center">
  <a href="https://dettato.giuseppem99.xyz"><img src="docs/immagini/copertina.webp" alt="Dettato. Tu parli. Io scrivo." width="820"></a>
</p>

<p align="center">
  <a href="https://play.google.com/store/apps/details?id=xyz.giuseppem99.dettato"><img src="https://play.google.com/intl/en_us/badges/static/images/badges/it_badge_web_generic.png" alt="Disponibile su Google Play" height="80"></a>
</p>

<p align="center">
  <a href="https://github.com/giuseppeM99/dettato/releases/latest">Scarica l'APK</a> ·
  <a href="https://dettato.giuseppem99.xyz">Sito</a> ·
  <a href="https://dettato.giuseppem99.xyz/privacy-policy.html">Privacy</a>
</p>

<p align="center">
  <img src="docs/immagini/dettatura.webp" alt="Le parole compaiono mentre parli" width="24%">
  <img src="docs/immagini/inserimento.webp" alt="Il testo inserito nel campo, con la tastiera abituale di nuovo aperta" width="24%">
  <img src="docs/immagini/avvio.webp" alt="I due passaggi iniziali: microfono e tastiera" width="24%">
  <img src="docs/immagini/scuro.webp" alt="La dettatura con il tema scuro" width="24%">
</p>

## Come si usa

La prima volta apri Dettato, consenti il microfono e attiva la tastiera. Poi, in qualsiasi app:

1. **Scegli Dettato** dal selettore delle tastiere. L'ascolto parte da solo.
2. **Parla.** Le parole compaiono mentre le dici, senza limiti di durata.
3. **Conferma.** Il testo entra nel campo e torna la tua tastiera. Se smetti di parlare, dopo 5 secondi fa tutto da solo.

Tieni premuto **Conferma** per inviare subito il messaggio, nelle app che lo permettono.

*Annulla* scarta il testo.

## Cosa aspettarsi

| | |
|---|---|
| **Internet** | Non serve, e l'app non ha il permesso di usarlo |
| **Privacy** | L'audio resta sul telefono e non viene salvato. L'unico permesso è il microfono |
| **Lingua** | Solo italiano, per ora |
| **Telefono** | Android 9 o successivo, a 64 bit |
| **Dimensioni** | Circa 36 MB, modello vocale compreso |
| **Precisione** | Può sbagliare, soprattutto con rumore di fondo: rileggi prima di inviare |

## Com'è fatta

L'app è in Java, senza dipendenze. Il riconoscimento usa [TinyASR](https://github.com/dkaraush/tinyasr), scritto in Rust, e Silero VAD capisce quando hai smesso di parlare.

- [Compilare Dettato](docs/COMPILARE.md)
- [Note tecniche](docs/NOTE-TECNICHE.md)

## Licenza

[GPL-3.0-or-later](LICENSE). TinyASR e il suo modello sono GPL-3.0-or-later, Silero VAD è MIT: le attribuzioni complete sono in [NOTICE.txt](src/main/assets/NOTICE.txt). Nessuna affiliazione con Telegram. Google Play e il logo di Google Play sono marchi di Google LLC.
