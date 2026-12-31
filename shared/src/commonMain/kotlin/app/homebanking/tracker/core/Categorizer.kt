package app.homebanking.tracker.core

/**
 * Assegna una categoria con regole locali: nessun dato lascia il telefono.
 *
 * @param learned scelte fatte dalla persona, con chiave [MerchantName.key].
 * @param available categorie esistenti: quelle predefinite possono essere state eliminate.
 */
class Categorizer(private val learned: Map<String, String>, private val available: Set<String>) {

    fun categorize(merchant: String?): String {
        val key = merchant?.let(MerchantName::key).orEmpty()
        if (key.isEmpty()) return DefaultCategories.OTHER

        // Una correzione manuale vince sempre sulle regole predefinite.
        learned[key]?.takeIf(available::contains)?.let { return it }

        // Si confrontano parole intere: "eni" non deve scattare dentro "Arsenico".
        val padded = " $key "
        val match = keywords.firstOrNull { (keyword, _) -> " $keyword " in padded }?.second
        return listOfNotNull(match?.id, match?.parentId).firstOrNull(available::contains) ?: DefaultCategories.OTHER
    }

    private companion object {
        // Prima le più lunghe, cioè le più specifiche: "amazon prime" deve vincere su "amazon".
        val keywords: List<Pair<String, DefaultCategory>> = DefaultCategories.all
            .filter { it.keywords.isNotEmpty() }
            .flatMap { category -> category.keywords.split('|').map { it to category } }
            .sortedByDescending { (keyword, _) -> keyword.length }
    }
}
