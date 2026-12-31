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

## Cosa si può fare

- **Riepilogo:** quanto si è speso, diviso per macroaree. Toccandone una si apre il suo grafico per
  sottocategorie, con le spese sotto.
- **Medie:** quanto si spende di solito al giorno, alla settimana e al mese, con una freccia che dice se si è
  sopra o sotto. Toccandola compare la percentuale. A metà mese il confronto è con la spesa abituale fino a
  quel giorno. La prima media arriva dopo una settimana di uso.
- **Spese straordinarie:** una vacanza o una riparazione si può escludere dalle medie; nei totali resta.
  L'elenco completo, anno per anno, è nel menu con i tre puntini.
- **Cambiare periodo:** frecce, scorrimento laterale, una colonna dell'andamento annuale oppure un tocco sul
  titolo per scegliere qualunque mese o un anno intero. In *Spese* i giorni in alto portano a quella data.
- **Categorie:** se ne creano, rinominano, spostano ed eliminano a piacere, su due livelli. Eliminandone una
  le spese restano: passano alla macroarea oppure a *Da classificare*.
- **Correggere una categoria:** un interruttore decide se vale per tutte le spese del negozio o solo per quella.

## Installare l'app sul telefono

Per l'uso vero serve la versione *release*, firmata con una chiave personale. La versione di prova che
si avvia con **Run** è leggibile da un computer autorizzato al debug: usarla solo con dati finti.

1. In Android Studio: *Build > Generate Signed App Bundle or APK > APK*.
2. La prima volta, creare la chiave con *Create new*. Salvarla **fuori dalla cartella del progetto** e
   tenerne una copia insieme alla password: senza, non si può più aggiornare l'app conservando i dati.
3. Scegliere *release*. L'APK finisce in `androidApp/release/androidApp-release.apk`.
   Play Protect può bloccare l'installazione dal telefono di app che leggono le notifiche: in quel caso si
   installa dal computer con il comando di [Aggiornare l'app](#aggiornare-lapp).
4. Nell'app, aprire le impostazioni e concedere l'accesso alle notifiche. Se la voce è bloccata:
   *Impostazioni > App > Home Banking Tracker > menu ⋮ > Consenti impostazioni con limitazioni*.
5. Se la pagina dell'accesso permette di scegliere le app, lasciare solo Google Wallet e isybank.
6. Verificare che Google Wallet e isybank mostrino una notifica a ogni pagamento.

Se sul telefono c'è un APK di prova scaricato in precedenza da GitHub, va disinstallato prima: ha un'altra
firma e lo stesso nome interno. I suoi dati vanno persi.

La versione di prova si installa come app separata, *Tracker (prova)*, e non tocca i dati di quella vera.

### Aggiornare l'app

**Non disinstallarla:** si perderebbero tutte le spese. La versione nuova prende il posto di quella vecchia.

1. Creare l'APK *release* con la **stessa chiave** della prima volta.
2. Attivare *Debug USB* sul telefono, collegarlo e, dalla cartella del progetto:
   ```bash
   adb install -r androidApp/release/androidApp-release.apk
   ```
3. Disattivare *Debug USB*.

La versione installata è scritta in fondo alla schermata *Categorie*.

### Cosa vede e cosa conserva

- Android consegna all'app **tutte** le notifiche. Il codice guarda da quale app arrivano e ignora subito
  quelle diverse da Google Wallet e isybank.
- L'app non ha il permesso di usare internet; la CI lo controlla a ogni modifica.
- L'accesso alle notifiche permetterebbe anche di chiuderle o di usarne i pulsanti. Il codice non lo fa,
  ma è una garanzia del codice, non di Android.
- Se riconosce un codice di sicurezza, salva solo l'orario. Il riconoscimento si basa su parole chiave e
  **può sbagliare**.
- I testi delle notifiche con più di 90 giorni si cancellano quando si apre l'app o il servizio si
  ricollega, anche se non esaminati. Le spese restano.
- Non esiste ancora un backup: disinstallare l'app o perdere il telefono cancella tutto.

### Se l'app segnala notifiche nascoste

Da Android 15 il sistema può oscurare le notifiche che sembrano contenere codici. **Usare questo comando
solo se mancano davvero dei pagamenti:** da quel momento Android consegna all'app il testo completo delle
notifiche di tutte le app, compresi i codici ricevuti per SMS.

```bash
adb shell appops set app.homebanking.tracker RECEIVE_SENSITIVE_NOTIFICATIONS allow
```

Per tornare indietro, e disattivare poi il debug USB:

```bash
adb shell appops set app.homebanking.tracker RECEIVE_SENSITIVE_NOTIFICATIONS default
```

### Se una spesa manca o è sbagliata

- **Manca:** aprire *notifiche non registrate* in fondo al *Riepilogo*. Ci finisce tutto ciò che non è
  chiaramente una spesa. Da lì la si crea o si copia il testo.
- **È sbagliata:** toccarla per correggerla. In fondo c'è la notifica originale, anche questa copiabile.

Il testo copiato nasconde IBAN e numeri lunghi, ma non i nomi: vanno tolti a mano prima di condividerlo.

## Test

Serve un JDK 17 o successivo; per l'app anche l'Android SDK, incluso in Android Studio.

```bash
./gradlew :shared:jvmTest                  # logica, pochi secondi
./gradlew :androidApp:testDebugUnitTest    # percorso completo con il database
```

Gli stessi test partono su GitHub a ogni pull request, che controlla anche che l'APK non abbia il
permesso di usare internet e non sia ispezionabile.

## Regola sui dati

Il repository è pubblico: niente notifiche, estratti conto o esportazioni reali. Gli esempi nei test
sono inventati; quelli ricavati da notifiche vere vanno resi anonimi.
