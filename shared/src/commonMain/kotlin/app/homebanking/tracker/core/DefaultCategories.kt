package app.homebanking.tracker.core

/**
 * Categoria con cui parte l'app. Sono solo un punto di partenza: la persona può rinominarle,
 * eliminarle e aggiungerne altre.
 *
 * @property parentId macroarea a cui appartiene, null se è essa stessa una macroarea.
 * @property color posizione nella tavolozza dell'app; le sottocategorie usano quello della macroarea.
 * @property keywords parole che, nel nome di un negozio, indicano questa categoria.
 */
data class DefaultCategory(
    val id: String,
    val name: String,
    val parentId: String? = null,
    val color: Int = 0,
    val keywords: String = "",
)

object DefaultCategories {
    /** Raccoglie ciò che non si sa classificare: è l'unica che non si può eliminare. */
    const val OTHER = "OTHER"

    val all: List<DefaultCategory> = buildList {
        fun area(id: String, name: String, color: Int, vararg children: DefaultCategory) {
            add(DefaultCategory(id, name, color = color))
            children.forEach { add(it.copy(parentId = id, color = color)) }
        }
        area(
            "HOME", "Casa", 0,
            DefaultCategory("HOME_RENT", "Affitto o mutuo", keywords = "affitto|mutuo"),
            DefaultCategory("HOME_BILLS", "Bollette", keywords = "enel|a2a|iren|hera|acea|plenitude"),
            DefaultCategory("HOME_PHONE", "Internet e telefono", keywords = "tim|vodafone|windtre|fastweb|iliad"),
            DefaultCategory("HOME_CARE", "Arredo e manutenzione", keywords = "ikea|leroy merlin"),
        )
        area(
            "GROCERIES", "Spesa", 2,
            DefaultCategory(
                "GROCERIES_FOOD", "Alimentari",
                keywords = "esselunga|coop|conad|lidl|eurospin|carrefour|aldi|pam|despar|penny|md|supermercato|alimentari",
            ),
            DefaultCategory("GROCERIES_HOUSE", "Igiene e pulizia", keywords = "tigota|tigotà|acqua sapone"),
        )
        area(
            "LEISURE", "Tempo libero", 6,
            DefaultCategory(
                "RESTAURANTS", "Bar e ristoranti",
                keywords = "bar|caffe|caffè|ristorante|trattoria|pizzeria|osteria|gelateria|mcdonald s|burger king" +
                    "|deliveroo|just eat|glovo",
            ),
            DefaultCategory(
                "SUBSCRIPTIONS", "Abbonamenti",
                keywords = "netflix|spotify|disney plus|amazon prime|dazn|youtube premium|icloud|google one",
            ),
            DefaultCategory("LEISURE_EVENTS", "Eventi e giochi", keywords = "cinema|teatro|museo|steam|ticketone"),
            DefaultCategory("LEISURE_SPORT", "Sport", keywords = "palestra|decathlon"),
            DefaultCategory("LEISURE_TRAVEL", "Viaggi", keywords = "booking|airbnb|ryanair|hotel"),
        )
        area(
            "EMERGENCY", "Emergenze", 7,
            DefaultCategory("EMERGENCY_REPAIRS", "Riparazioni"),
            DefaultCategory("EMERGENCY_HEALTH", "Cure urgenti"),
            DefaultCategory("EMERGENCY_OTHER", "Imprevisti"),
        )
        area(
            "TRANSPORT", "Trasporti", 3,
            DefaultCategory("TRANSPORT_FUEL", "Carburante", keywords = "eni|q8|tamoil|esso"),
            DefaultCategory("TRANSPORT_PUBLIC", "Mezzi e taxi", keywords = "trenitalia|italo|atm|atac|trenord|uber|taxi"),
            DefaultCategory("TRANSPORT_ROAD", "Pedaggi e parcheggi", keywords = "autostrade|telepass|parcheggio"),
        )
        area(
            "HEALTH", "Salute", 5,
            DefaultCategory("HEALTH_PHARMACY", "Farmacia", keywords = "farmacia|parafarmacia"),
            DefaultCategory("HEALTH_VISITS", "Visite", keywords = "ospedale|dentista|ottica"),
        )
        area(
            "SHOPPING", "Acquisti", 4,
            DefaultCategory("SHOPPING_CLOTHES", "Abbigliamento", keywords = "zalando|zara|h m"),
            DefaultCategory("SHOPPING_TECH", "Elettronica", keywords = "mediaworld|unieuro"),
            DefaultCategory("SHOPPING_ONLINE", "Online", keywords = "amazon"),
        )
        add(DefaultCategory(OTHER, "Da classificare", color = NEUTRAL_COLOR))
    }

    /** Grigio, fuori dalla tavolozza: "da classificare" non è un'area di spesa. */
    const val NEUTRAL_COLOR = -1
}
