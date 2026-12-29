# HomeBankingTracker

App Android personale che registra le spese leggendo le notifiche di Google Wallet e della banca,
le categorizza e ne mostra le statistiche. I dati restano sul telefono; in futuro potranno passare
a un server di casa.

## Struttura

| Modulo | Contenuto |
| --- | --- |
| `shared` | Logica in Kotlin Multiplatform: lettura delle notifiche, doppioni, categorie |

`shared` non dipende da Android: si prova in pochi secondi e si può riusare su iPhone o su un server.

## Test

Serve un JDK 17 o successivo.

```bash
./gradlew :shared:jvmTest
```

Gli stessi test partono su GitHub a ogni pull request.

## Regola sui dati

Il repository è pubblico: niente notifiche, estratti conto o esportazioni reali. Gli esempi nei test
sono inventati; quelli ricavati da notifiche vere vanno resi anonimi.
