package app.homebanking.tracker.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.homebanking.tracker.R

private enum class TabItem(val tab: Tab, @param:StringRes val label: Int, @param:DrawableRes val icon: Int) {
    OVERVIEW(Tab.OVERVIEW, R.string.overview, R.drawable.ic_overview),
    EXPENSES(Tab.EXPENSES, R.string.expenses, R.drawable.ic_expenses),
    CATEGORIES(Tab.CATEGORIES, R.string.categories, R.drawable.ic_categories),
}

/** Cornice dell'app: barra in basso, pulsante per aggiungere e schermata corrente. */
@Composable
fun TrackerScreen(
    viewModel: TrackerViewModel,
    hasNotificationAccess: Boolean,
    version: String,
    onOpenAccessSettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val tab by viewModel.tab.collectAsStateWithLifecycle()
    val screens by viewModel.screens.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    UndoDelete(viewModel, snackbar)

    BackHandler(enabled = screens.isNotEmpty() || tab != Tab.OVERVIEW) {
        if (screens.isNotEmpty()) viewModel.goBack() else viewModel.selectTab(Tab.OVERVIEW)
    }

    val current = screens.lastOrNull()
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            if (current !is Screen.Editor) {
                NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    TabItem.entries.forEach { item ->
                        NavigationBarItem(
                            selected = tab == item.tab,
                            onClick = { viewModel.selectTab(item.tab) },
                            icon = { Icon(painterResource(item.icon), null) },
                            label = { Text(stringResource(item.label)) },
                        )
                    }
                }
            }
        },
        floatingActionButton = {
            if (current !is Screen.Editor && (current != null || tab != Tab.CATEGORIES)) {
                FloatingActionButton(
                    onClick = {
                        // Dal registro delle straordinarie si aggiunge una spesa straordinaria.
                        viewModel.open(Screen.Editor(null, emptyList(), extraordinary = current == Screen.Extraordinary))
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                ) { Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add_expense)) }
            }
        },
    ) { insets ->
        // Tornando indietro ogni schermata ritrova la posizione in cui era.
        val saved = rememberSaveableStateHolder()
        val key = if (current == null) tab.name else "${screens.size}:${current.stateKey}"
        saved.SaveableStateProvider(key) {
            Box(Modifier.padding(insets).consumeWindowInsets(insets)) {
                if (current == null) {
                    TabContent(viewModel, tab, state, hasNotificationAccess, version, onOpenAccessSettings)
                } else {
                    OpenScreen(viewModel, current, state)
                }
            }
        }
        // Lo stato di ciò che è stato chiuso si dimentica: riaprendo si riparte da zero.
        val openKeys = screens.mapIndexed { index, screen -> "${index + 1}:${screen.stateKey}" }
        // L'elenco sopravvive alla chiusura da parte di Android, come lo stato che deve ripulire.
        var known by rememberSaveable { mutableStateOf(ArrayList<String>()) }
        LaunchedEffect(openKeys) {
            (known - openKeys.toSet()).forEach(saved::removeState)
            known = ArrayList(openKeys)
        }
    }
}

private val Screen.stateKey: String
    get() = when (this) {
        is Screen.Area -> "area:$areaId"
        Screen.Skipped -> "skipped"
        Screen.Extraordinary -> "extraordinary"
        is Screen.Editor -> "editor:${expense?.id}:${notifications.firstOrNull()?.id}"
    }

@Composable
private fun TabContent(
    viewModel: TrackerViewModel,
    tab: Tab,
    state: UiState,
    hasNotificationAccess: Boolean,
    version: String,
    onOpenAccessSettings: () -> Unit,
) = when (tab) {
    Tab.OVERVIEW -> OverviewScreen(
        state = state,
        hasNotificationAccess = hasNotificationAccess,
        onOpenAccessSettings = onOpenAccessSettings,
        onChangePeriod = viewModel::showPeriod,
        onOpenArea = { viewModel.open(Screen.Area(it)) },
        onOpenSkipped = { viewModel.open(Screen.Skipped) },
        onOpenExtraordinary = { viewModel.open(Screen.Extraordinary) },
        onOpenDoubts = viewModel::showDoubts,
    )
    Tab.EXPENSES -> ExpensesScreen(
        state = state,
        onChangePeriod = viewModel::showPeriod,
        onEdit = viewModel::openExpense,
        onResolveDoubt = viewModel::resolveDoubt,
        onOpenSkipped = { viewModel.open(Screen.Skipped) },
        onOpenExtraordinary = { viewModel.open(Screen.Extraordinary) },
    )
    Tab.CATEGORIES -> CategoriesScreen(
        tree = state.tree,
        version = version,
        onSave = { id, name, parentId, color -> viewModel.saveCategory(id, name, parentId, color) },
        onDelete = viewModel::deleteCategory,
    )
}

@Composable
private fun OpenScreen(viewModel: TrackerViewModel, screen: Screen, state: UiState) = when (screen) {
    is Screen.Area -> AreaScreen(
        state = state,
        areaId = screen.areaId,
        onBack = viewModel::goBack,
        onChangePeriod = viewModel::showPeriod,
        onEdit = viewModel::openExpense,
        onResolveDoubt = viewModel::resolveDoubt,
    )
    Screen.Skipped -> SkippedScreen(
        notifications = state.skipped,
        onBack = viewModel::goBack,
        onCreateExpense = { viewModel.open(Screen.Editor(null, listOf(it))) },
        onDismiss = viewModel::dismissNotification,
    )
    Screen.Extraordinary -> {
        val expenses by viewModel.extraordinary.collectAsStateWithLifecycle()
        ExtraordinaryScreen(expenses, state.tree, viewModel::goBack, viewModel::openExpense, viewModel::resolveDoubt)
    }
    is Screen.Editor -> EditorScreen(
        editor = screen,
        tree = state.tree,
        onBack = viewModel::goBack,
        onSave = viewModel::save,
        onDelete = viewModel::delete,
        onCreateCategory = { name, parentId, color, onSaved ->
            viewModel.saveCategory(null, name, parentId, color, onSaved)
        },
    )
}

@Composable
private fun UndoDelete(viewModel: TrackerViewModel, snackbar: SnackbarHostState) {
    val deleted by viewModel.deleted.collectAsStateWithLifecycle()
    val message = stringResource(R.string.deleted)
    val undo = stringResource(R.string.undo)
    LaunchedEffect(deleted) {
        if (deleted == null) return@LaunchedEffect
        val result = snackbar.showSnackbar(message, undo, duration = SnackbarDuration.Long)
        if (result == SnackbarResult.ActionPerformed) viewModel.undoDelete() else viewModel.forgetDeleted()
    }
}
