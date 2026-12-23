package io.github.easybuster200.wardrobe

import android.app.UiModeManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.easybuster200.wardrobe.data.ThemeMode
import io.github.easybuster200.wardrobe.ui.AddScreen
import io.github.easybuster200.wardrobe.ui.BackupScreen
import io.github.easybuster200.wardrobe.ui.CanvasScreen
import io.github.easybuster200.wardrobe.ui.EditScreen
import io.github.easybuster200.wardrobe.ui.HomeScreen
import io.github.easybuster200.wardrobe.ui.ItemScreen
import io.github.easybuster200.wardrobe.ui.LocalNavVisibility
import io.github.easybuster200.wardrobe.ui.LocalSharedTransition
import io.github.easybuster200.wardrobe.ui.SettingsScreen
import io.github.easybuster200.wardrobe.ui.CategoriesScreen
import io.github.easybuster200.wardrobe.ui.LocalCategories
import io.github.easybuster200.wardrobe.ui.UpdateDialog
import io.github.easybuster200.wardrobe.ui.repository
import io.github.easybuster200.wardrobe.ui.WardrobeTheme

class MainActivity : ComponentActivity() {
    override fun onStart() {
        super.onStart()
        // Test builds have a different signature, so a released version could never replace them.
        if (!BuildConfig.DEBUG) (application as WardrobeApp).updater.checkDaily()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        (application as WardrobeApp).updater.removeOldDownloads()
        val repository = (application as WardrobeApp).repository
        setContent {
            val mode by repository.themeMode.collectAsState(initial = null)
            // Wait for the saved choice so the app never flashes the wrong theme.
            val theme = mode ?: return@setContent
            val dark = when (theme) {
                ThemeMode.System -> isSystemInDarkTheme()
                ThemeMode.Light -> false
                ThemeMode.Dark -> true
            }
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val bars = if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear)
                enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
            }
            LaunchedEffect(theme) {
                if (Build.VERSION.SDK_INT >= 31) {
                    getSystemService(UiModeManager::class.java).setApplicationNightMode(
                        when (theme) {
                            ThemeMode.System -> UiModeManager.MODE_NIGHT_AUTO
                            ThemeMode.Light -> UiModeManager.MODE_NIGHT_NO
                            ThemeMode.Dark -> UiModeManager.MODE_NIGHT_YES
                        }
                    )
                }
            }
            WardrobeTheme(dark) { Navigation() }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Navigation() {
    val repository = repository()
    // Every screen needs them, so wait for the database; it answers at once.
    val categories = repository.categories.collectAsState(initial = null).value ?: return
    val nav = rememberNavController()
    // Ignores a second tap while the screen is already on its way out.
    val back: () -> Unit = { if (nav.previousBackStackEntry != null) nav.popBackStack() }
    val id = listOf(navArgument("id") { type = NavType.LongType })
    SharedTransitionLayout {
        CompositionLocalProvider(LocalSharedTransition provides this, LocalCategories provides categories) {
            NavHost(nav, startDestination = "home") {
                composable("home") {
                    CompositionLocalProvider(LocalNavVisibility provides this) {
                        HomeScreen(
                            onAdd = { nav.navigate("add?uris=${Uri.encode(it.joinToString("\n"))}") },
                            onItem = { nav.navigate("item/$it") },
                            onOutfit = { nav.navigate("outfit/$it") },
                            onSettings = { nav.navigate("settings") },
                            onBackup = { nav.navigate("backup") },
                        )
                        // Only here and in Settings, so it never interrupts adding clothes or building an outfit.
                        UpdateDialog()
                    }
                }
                composable("add?uris={uris}") { AddScreen(it.arguments?.getString("uris").orEmpty().lines().map(Uri::parse), back) }
                composable("item/{id}", id) {
                    val itemId = it.arguments!!.getLong("id")
                    CompositionLocalProvider(LocalNavVisibility provides this) {
                        ItemScreen(
                            itemId, onBack = back, onEdit = { nav.navigate("edit/$itemId") },
                            onOutfit = { outfit -> nav.navigate("outfit/$outfit") }, onNewOutfit = { nav.navigate("outfit/0?item=$itemId") },
                        )
                    }
                }
                composable("edit/{id}", id) { EditScreen(it.arguments!!.getLong("id"), back) }
                composable("outfit/{id}?item={item}", id + navArgument("item") { type = NavType.LongType; defaultValue = 0L }) {
                    CanvasScreen(it.arguments!!.getLong("id"), it.arguments!!.getLong("item"), back)
                }
                composable("settings") { SettingsScreen(back, onCategories = { nav.navigate("categories") }, onBackup = { nav.navigate("backup") }) }
                composable("categories") { CategoriesScreen(null, back, onOpen = { nav.navigate("categories/$it") }) }
                composable("categories/{id}", id) { CategoriesScreen(it.arguments!!.getLong("id"), back, onOpen = {}) }
                composable("backup") { BackupScreen(back) }
            }
        }
    }
}
