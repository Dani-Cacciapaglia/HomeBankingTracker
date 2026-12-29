package app.homebanking.tracker.core

enum class Category(val label: String) {
    GROCERIES("Spesa"),
    RESTAURANTS("Bar e ristoranti"),
    TRANSPORT("Trasporti"),
    HOME("Casa e bollette"),
    HEALTH("Salute"),
    SHOPPING("Shopping"),
    SUBSCRIPTIONS("Abbonamenti"),
    LEISURE("Tempo libero"),
    OTHER("Da classificare"),
}

/**
 * Assegna una categoria con regole locali: nessun dato lascia il telefono.
 *
 * @param learned scelte fatte dalla persona, con chiave [MerchantName.key].
 */
class Categorizer(private val learned: Map<String, Category> = emptyMap()) {

    fun categorize(merchant: String?): Category {
        val key = merchant?.let(MerchantName::key).orEmpty()
        if (key.isEmpty()) return Category.OTHER

        // Una correzione manuale vince sempre sulle regole predefinite.
        learned[key]?.let { return it }

        val padded = " $key "
        return defaults.firstOrNull { (keyword, _) -> " $keyword " in padded }?.second ?: Category.OTHER
    }

    private companion object {
        // Si confrontano parole intere: "eni" non deve scattare dentro "Arsenico".
        // L'ordine conta: le voci più specifiche vanno prima (amazon prime, poi amazon).
        val defaults: List<Pair<String, Category>> = listOf(
            Category.SUBSCRIPTIONS to "netflix|spotify|disney plus|amazon prime|dazn|youtube premium|icloud|google one",
            Category.GROCERIES to "esselunga|coop|conad|lidl|eurospin|carrefour|aldi|pam|despar|penny|md|supermercato|alimentari",
            Category.RESTAURANTS to "bar|caffe|caffè|ristorante|trattoria|pizzeria|osteria|gelateria|mcdonald s|burger king|deliveroo|just eat|glovo",
            Category.TRANSPORT to "trenitalia|italo|atm|atac|trenord|uber|taxi|autostrade|telepass|eni|q8|tamoil|esso|parcheggio",
            Category.HOME to "enel|a2a|iren|hera|acea|plenitude|tim|vodafone|windtre|fastweb|iliad|ikea|leroy merlin",
            Category.HEALTH to "farmacia|parafarmacia|ospedale|dentista|ottica",
            Category.SHOPPING to "amazon|zalando|zara|decathlon|mediaworld|unieuro|h m",
            Category.LEISURE to "cinema|teatro|museo|palestra|steam|ticketone",
        ).flatMap { (category, keywords) -> keywords.split('|').map { it to category } }
    }
}
