# Compilare Dettato

Linux x86_64 con Python 3, JDK 21, binutils, unzip e l'SDK Android (piattaforma 36.1, Build Tools 37.0.0, NDK 30.0.16248370).

```sh
export JAVA_HOME=/percorso/jdk-21
export ANDROID_HOME="$HOME/Android/Sdk"
./scripts/rust-local.sh   # Rust 1.96.0 in .tools, solo la prima volta
./gradlew assembleRelease # build/outputs/apk/release/Dettato-release.apk
./scripts/verify.sh       # controlla l'APK: firma, permessi, contenuto
./scripts/test.sh         # test del motore, richiede cc, espeak e ffmpeg
```

Gradle compila anche la parte Rust e C ([native.gradle](../native/native.gradle)). Usa Rust da `.tools` se c'è, altrimenti quello installato nel sistema. Per l'emulatore: `./gradlew -Pabi=x86_64 assembleDebug`.

Senza `keystore.properties` la release è firmata con la chiave debug, buona solo per provarla. Per pubblicare, crea il file nella radice (è ignorato da git):

```properties
storeFile=/percorso/chiave.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Per il Play Store, con la chiave di upload:

```sh
./gradlew -Pkeystore=/percorso/chiave-di-upload.properties bundleRelease
```

## GitHub Actions

Ogni push su `main` e ogni pull request compila, prova il motore e verifica l'APK con una chiave di prova. Un tag uguale alla versione (per esempio `v1.0`) firma l'APK con la chiave definitiva e lo pubblica nelle Release. Servono due secrets:

- `KEYSTORE_BASE64`: il file `.jks`, da `base64 -w0 dettato-release-2026.jks`
- `KEYSTORE_PASSWORD`: la password, cioè `storePassword` in `keystore.properties`

## Struttura

- `src/main` app Android in Java, senza dipendenze
- `native` ponte JNI, compilazione nativa e test del motore
- `vendor/tinyasr` sorgenti TinyASR originali
- `scripts` installazione di Rust, test e verifica dell'APK
- `docs` questa guida e le [note tecniche](NOTE-TECNICHE.md)

## Licenza

GPL-3.0-or-later, vedi [LICENSE](../LICENSE). Usa [TinyASR](https://github.com/dkaraush/tinyasr) e il suo modello (GPL-3.0-or-later) e Silero VAD (MIT). Attribuzioni complete in [NOTICE.txt](../src/main/assets/NOTICE.txt). Nessuna affiliazione con Telegram.
