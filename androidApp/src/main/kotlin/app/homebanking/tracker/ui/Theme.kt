package app.homebanking.tracker.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * Tema scuro ma non nero: la profondità si legge dalle superfici, che si schiariscono salendo
 * (sfondo, schede, elementi dentro le schede), senza ombre né bianco puro.
 */
private val colors = darkColorScheme(
    primary = Color(0xFF7FD8C0),
    onPrimary = Color(0xFF07382D),
    primaryContainer = Color(0xFF1F4A40),
    onPrimaryContainer = Color(0xFFB5F0E0),
    secondary = Color(0xFFB4C7DC),
    onSecondary = Color(0xFF1E3040),
    secondaryContainer = Color(0xFF2B3A49),
    onSecondaryContainer = Color(0xFFD5E4F3),
    background = Color(0xFF14171D),
    onBackground = Color(0xFFE9ECF1),
    surface = Color(0xFF14171D),
    onSurface = Color(0xFFE9ECF1),
    surfaceVariant = Color(0xFF282D37),
    onSurfaceVariant = Color(0xFFAEB6C4),
    surfaceContainerLowest = Color(0xFF101318),
    surfaceContainerLow = Color(0xFF191D24),
    surfaceContainer = Color(0xFF1D2129),
    surfaceContainerHigh = Color(0xFF232832),
    surfaceContainerHighest = Color(0xFF2C323D),
    outline = Color(0xFF6E7788),
    outlineVariant = Color(0xFF343B48),
    error = Color(0xFFFFB4A9),
    onError = Color(0xFF5F150E),
    errorContainer = Color(0xFF54302C),
    onErrorContainer = Color(0xFFFFDAD4),
)

private val typography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontSize = 40.sp, fontWeight = FontWeight.SemiBold).withAlignedDigits(),
        headlineSmall = headlineSmall.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold).withAlignedDigits(),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold).withAlignedDigits(),
        bodyLarge = bodyLarge.withAlignedDigits(),
        bodyMedium = bodyMedium.withAlignedDigits(),
    )
}

/** Cifre tutte della stessa larghezza: gli importi in colonna restano allineati. */
private fun TextStyle.withAlignedDigits() = copy(fontFeatureSettings = "tnum")

@Composable
fun TrackerTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = colors,
    typography = typography,
    shapes = Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(24.dp)),
    content = content,
)

/** Colore di una macroarea con il nome da leggere a chi non lo distingue o non vede lo schermo. */
class CategoryColor(val name: String, val color: Color)

/**
 * Tavolozza per le macroaree. Ordine e tinte sono stati verificati sullo sfondo delle schede per
 * contrasto e daltonismo; accanto al colore c'è comunque sempre il nome.
 */
val categoryPalette = listOf(
    CategoryColor("Blu", Color(0xFF338CED)),
    CategoryColor("Arancione", Color(0xFFE76624)),
    CategoryColor("Turchese", Color(0xFF00A888)),
    CategoryColor("Giallo", Color(0xFFD28E05)),
    CategoryColor("Rosa", Color(0xFFE24D8B)),
    CategoryColor("Verde", Color(0xFF0AAC23)),
    CategoryColor("Viola", Color(0xFF9887EF)),
    CategoryColor("Rosso", Color(0xFFEB6263)),
)

val neutralCategoryColor = Color(0xFF7D8696)

/** Gruppo "Altre" dell'anello, diverso dal grigio delle spese da classificare. */
val groupedCategoryColor = Color(0xFFB9C1CE)

fun paletteColor(index: Int): Color = categoryPalette.getOrNull(index)?.color ?: neutralCategoryColor

/** Colore di una categoria: le sottocategorie sono sfumature della loro macroarea. */
fun CategoryTree.displayColor(id: String): Color {
    val areaId = areaOf(id)
    val base = paletteColor(colorOf(id))
    if (areaId == id) return base
    // Il tono dipende dalla posizione, non dall'importo: cambiando mese il colore resta lo stesso.
    val siblings = childrenOf(areaId)
    val index = siblings.indexOfFirst { it.id == id }.coerceAtLeast(0)
    // Toni chiari e scuri alternati, perché due vicini nell'elenco si distinguano bene.
    val step = if (index % 2 == 0) index / 2 else (siblings.size + 1) / 2 + index / 2
    return lerp(base, Color(0xFFF2F4F8), MAX_LIGHTENING * step / (siblings.size - 1).coerceAtLeast(1))
}

private const val MAX_LIGHTENING = 0.72f
