package app.homebanking.tracker

import android.app.Application
import app.homebanking.tracker.data.ExpenseRepository
import app.homebanking.tracker.data.TrackerDatabase

/**
 * Punto unico in cui si creano gli oggetti condivisi. Servizio e schermata devono usare lo stesso
 * repository, altrimenti il controllo dei doppioni non sarebbe affidabile.
 */
class TrackerApp : Application() {
    val repository: ExpenseRepository by lazy { ExpenseRepository(TrackerDatabase.open(this)) }
}
