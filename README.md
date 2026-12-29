# HomeBankingTracker

App Android personale che registra le spese leggendo le notifiche di Google Wallet e della banca,
le categorizza e ne mostra le statistiche. I dati restano sul telefono; in futuro potranno passare
a un server di casa.

## Struttura

| Modulo | Contenuto |
| --- | --- |
| `shared` | Logica in Kotlin Multiplatform: lettura delle notifiche, doppioni, categorie |
| `androidApp` | App Android: ascolto delle notifiche, database Room, schermate in Compose |

`shared` non dipende da Android: si prova in pochi secondi e si può riusare su iPhone o su un server.

## Provare l'app sul telefono

1. Aprire il progetto con Android Studio, collegare il telefono via USB con il debug attivo e premere **Run**.
   In alternativa, scaricare `apk-di-prova` dall'ultima esecuzione della CI su GitHub.
2. Nell'app, aprire le impostazioni e concedere l'accesso alle notifiche. Se la voce è bloccata:
   *Impostazioni > App > Home Banking Tracker > menu ⋮ > Consenti impostazioni con limitazioni*.
3. Verificare che Google Wallet e isybank mostrino una notifica a ogni pagamento.

Gli APK della CI sono solo per una prova: ognuno ha una firma diversa, quindi per installarne uno nuovo
bisogna disinstallare il precedente e **si perdono i dati**. Per l'uso quotidiano conviene Android Studio.

### Se l'app segnala notifiche nascoste

Da Android 15 il sistema può oscurare le notifiche che sembrano contenere codici. Con il telefono
collegato al computer:

```bash
adb shell appops set app.homebanking.tracker RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

Così l'app può leggere anche notifiche con codici veri: per questo scarta quelle che li contengono
prima di salvarle.

### Se una spesa manca o è sbagliata

- **Manca:** aprire *notifiche non registrate* dalla schermata principale. Da lì si crea la spesa o si copia il testo.
- **È sbagliata:** toccarla per correggerla. In fondo c'è la notifica originale, anche questa copiabile.

Il testo copiato nasconde IBAN e numeri lunghi, ma non i nomi: vanno tolti a mano prima di condividerlo.

## Test

Serve un JDK 17 o successivo; per l'app anche l'Android SDK, incluso in Android Studio.

```bash
./gradlew :shared:jvmTest                  # logica, pochi secondi
./gradlew :androidApp:testDebugUnitTest    # percorso completo con il database
```

Gli stessi test partono su GitHub a ogni pull request, che controlla anche che l'APK non abbia il
permesso di usare internet.

## Regola sui dati

Il repository è pubblico: niente notifiche, estratti conto o esportazioni reali. Gli esempi nei test
sono inventati; quelli ricavati da notifiche vere vanno resi anonimi.
