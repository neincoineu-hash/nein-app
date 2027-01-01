# N€IN pre Android

Aktuálna natívna aplikácia N€IN, verzia **3.9.2** (`versionCode 55`). Zdroj je v Jave a používa Android Views. Gradle obsahuje jediný aplikačný modul: `:browser`.

## Funkcie

- Novinky a komiksy načítavané z `neincoin.eu`, offline cache a pokračovanie v čítaní.
- Interná čítačka PDF a PDF nástroje na otváranie, spájanie, rozdelenie, kompresiu, konverziu a úpravu strán.
- Faktúry, doklady, výdavky, prehľady a viacmenové platby vrátane N€IN/SOL konverzie.
- Sledovanie verejných Solana adries, zostatky N€IN/SOL, fiat prepočet a Solana Pay QR.
- NFT galéria a odkazy na existujúce trhoviská.
- Štyri jazyky, tri témy, biometrické uzamknutie a plná šifrovaná lokálna záloha.
- Interné otváranie webových odkazov, PDF a odkazov `neincoin.eu`; podpisovanie platieb sa odovzdáva pripojenej peňaženke.

Aplikácia neobsahuje Windows synchronizáciu, Google Drive zálohu, Meme Studio ani Control Room. Pri prvom spustení odstráni iba lokálne pozostatky zrušených cloudových pripojení.

## Požiadavky

- Java 17
- Android SDK platforma `android-36`
- Gradle wrapper 8.9 a Android Gradle Plugin 8.6.1
- `minSdk 26`, `targetSdk 35`
- Lokálny `local.properties` s cestou `sdk.dir`

## Build a JVM testy

V adresári `android/`:

```bash
./gradlew.bat :browser:testDebugUnitTest :browser:lintDebug :browser:assembleDebug :browser:assembleRelease
```

Debug APK:

```text
android/browser/build/outputs/apk/debug/browser-debug.apk
```

Release APK:

```text
android/browser/build/outputs/apk/release/browser-release.apk
```

Ak existuje lokálny `keystore.properties`, release sa podpíše lokálnym kľúčom. Súkromný kľúč, heslá, `keystore.properties`, `local.properties` a build výstupy nepatria do verejnej distribúcie; sú v `.gitignore`.

## Instrumentované testy

Testy sa spúšťajú na emulátore alebo testovacom zariadení s variantom `.debug`, nie v osobných údajoch produkčnej aplikácie. Pre lokálne feedy a video treba v samostatnom termináli spustiť server a presmerovať port do emulátora:

```bash
python -m http.server 8765 --bind 127.0.0.1 --directory ../web
adb reverse tcp:8765 tcp:8765
```

Potom:

```bash
./gradlew.bat :browser:assembleDebug :browser:assembleDebugAndroidTest
adb install -r browser/build/outputs/apk/debug/browser-debug.apk
adb install -r browser/build/outputs/apk/androidTest/debug/browser-debug-androidTest.apk
adb shell am instrument -w eu.neincoin.app.debug.test/eu.neincoin.app.PdfContinuousViewInstrumentedTest
```

Hlavný runner pokrýva PDF, peňaženku, Solana Pay, NFT, novinky, komiksy, faktúry, výdavky, zálohy, prehliadač a migrácie. Samostatné instrumentácie pre faktúry a video novinky zostávajú zachované. Ak virtuálny GPU dekodér zlyhá, spustite emulátor s `-gpu swiftshader_indirect`.

## Dáta a bezpečnosť

- Produkčné feedy používajú HTTPS; debug variant používa lokálnu adresu `127.0.0.1:8765` pre novinky.
- Interný prehliadač blokuje nezabezpečené HTTP a externé schémy otvára až po potvrdení.
- Záloha je lokálna a šifrovaná heslom. Neexportuje seed, súkromné kľúče, prihlasovacie tokeny ani tajné hodnoty peňaženky.
- Staršie nastavenia a zálohy sa obnovujú cez zachované migračné a validačné cesty.
- Release používa R8 a zmenšovanie zdrojov; instrumentované testy a testovacie pomocníci sa do release APK nedostanú.
