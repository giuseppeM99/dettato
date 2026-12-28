# Note tecniche

## Confini

Solo RECORD_AUDIO. Nessun account, rete, overlay o accessibilità. Nessun testo circostante letto. Audio mono 16 kHz e risultato restano in memoria, senza log o salvataggio intenzionale dell’app. I soli file temporanei sono pesi pubblici decompressi nella cache privata, eliminati dopo il caricamento. L’app destinataria può conservare il testo inserito. Il risultato viene scartato se cambiano sessione o connessione o se la finestra si chiude. Il calcolo nativo già partito può terminare in background.

Nessun tipo di campo è escluso, password comprese: l’anteprima mostra in chiaro quello che detti. La dettatura parte solo a telefono sbloccato. Nessuna garanzia di precisione, soprattutto con parlato breve, rumore o sintetizzatori. Solo italiano, senza punteggiatura comandata. Il rumore può ritardare lo stop e una voce debole può anticiparlo. Il tempo mostrato segue l’audio elaborato. Una CPU lenta può causare ritardi e perdita di campioni se il dispositivo è sovraccarico. Una coda in RAM contiene al massimo 10 secondi di audio in attesa di elaborazione. Se si riempie la sessione si interrompe con errore.

Tenendo premuto Conferma, dopo commitText viene chiamato una sola volta performEditorAction(IME_ACTION_SEND), solo se il campo dichiara quell’azione o è un campo a più righe di Telegram ufficiale, che non la dichiara ma la gestisce. Nei campi di Telegram che non la gestiscono, come le didascalie, può aggiungere un a capo.

Da Android 11 il microfono è aperto come privato (setPrivacySensitive): altrimenti, con un’altra registrazione in corso, Android darebbe silenzio alla tastiera. Durante la dettatura possono quindi restare senza audio le altre app che registrano.

## Origine e licenze

- [TinyASR](https://github.com/dkaraush/tinyasr/tree/39021c5372df3d311c9968583c60331e03ab097b) sorgente Rust, header C e documentazione in vendor/tinyasr, identici agli originali, senza demo web o modelli estranei. API streaming, lingua it, beam 4, due thread. `native/native.gradle` aggiunge `native/speech.rs`, che espone lo stato Silero per lo stop automatico, a una copia di build della libreria, lasciando intatti gli originali. Gli eventi partial sostituiscono la bozza, commit stabilizza le parole in RAM e replace sostituisce la trascrizione. Solo alla fine viene chiamato commitText. JNI originale in native/bridge.c.
- [Modelli e scheda](https://huggingface.co/TelegramMessenger/TinyASR/tree/7a22af6ecb5b28aab96afb92be6b528b079a4d7d) con en-es-it-pt.tzf.gz (INT4, 32 201 841 byte, SHA-256 7f2dcfcf16abd076769291aff538afa48ae08697c1ec69b90c7b9896f28b2e20) e silero_vad.onnx.gz (1 936 861 byte, SHA-256 4f4fd094f7d05a852d037c5c190c91fd2c0b87047f4f788da63ad7322e7fbc13). Asset gzip rinominati model.bin e vad.bin per evitare la decompressione automatica di AAPT.
- README upstream e Cargo indicano GPL-3.0-or-later per TinyASR, README estende ai modelli. Silero VAD MIT. Vedi LICENSE, vendor/tinyasr/README.md e src/main/assets/NOTICE.txt con attribuzioni e licenze. Distribuire insieme ai sorgenti corrispondenti. Nessun codice FUTO.

- Back predittivo: solo API pubbliche Android (`Dialog.getOnBackInvokedDispatcher`, `OnBackInvokedCallback`, `OnBackInvokedDispatcher.PRIORITY_OVERLAY`, API 33+) più `onKeyDown/onKeyUp` per gli host legacy. Nessuna API nascosta, riflessione, overlay o accessibilità. Riferimenti AOSP (android16-release): `InputMethodService.registerDefaultOnBackInvokedCallback` e `compatHandleBack`; `ImeOnBackInvokedDispatcher`; `WindowOnBackInvokedDispatcher.registerOnBackInvokedCallbackUnchecked`; `ImeBackAnimationController.onBackInvoked`; `ViewRootImpl.NativePreImeInputStage.doOnBackKeyEvent`.
