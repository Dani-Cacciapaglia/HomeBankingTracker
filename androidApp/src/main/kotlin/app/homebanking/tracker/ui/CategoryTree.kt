package app.homebanking.tracker.ui

import app.homebanking.tracker.core.DefaultCategories
import app.homebanking.tracker.data.CategoryEntity

/** Categorie organizzate in macroaree, con le ricerche che servono alle schermate. */
class CategoryTree(categories: List<CategoryEntity> = emptyList()) {
    private val byId = categories.associateBy { it.id }
    private val byParent = categories.groupBy { it.parentId }

    val areas: List<CategoryEntity> get() = byParent[null].orEmpty()

    fun find(id: String): CategoryEntity? = byId[id]

    fun childrenOf(areaId: String): List<CategoryEntity> = byParent[areaId].orEmpty()

    /** Macroarea di una categoria. Un id sconosciuto finisce tra le spese da classificare. */
    fun areaOf(id: String): String {
        val category = byId[id] ?: return DefaultCategories.OTHER
        return category.parentId?.takeIf(byId::containsKey) ?: category.id
    }

    fun nameOf(id: String): String = byId[id]?.name ?: "Da classificare"

    /** "Casa · Bollette", oppure solo "Casa" per una macroarea. */
    fun fullNameOf(id: String): String {
        val areaId = areaOf(id)
        return if (areaId == id || id !in byId) nameOf(areaId) else "${nameOf(areaId)} · ${nameOf(id)}"
    }

    fun colorOf(id: String): Int = byId[areaOf(id)]?.color ?: DefaultCategories.NEUTRAL_COLOR

    /** Evita due nomi uguali nello stesso elenco, che sarebbero indistinguibili. */
    fun isNameTaken(name: String, parentId: String?, exceptId: String?): Boolean =
        byParent[parentId].orEmpty().any { it.id != exceptId && it.name.equals(name.trim(), ignoreCase = true) }
}
