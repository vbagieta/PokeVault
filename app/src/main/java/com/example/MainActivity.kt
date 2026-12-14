package com.example

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.FloatingVaultNavBar
import com.example.ui.components.Routes
import com.example.ui.screens.ChartScreen
import com.example.ui.screens.ChartViewModel
import com.example.ui.screens.CollectionScreen
import com.example.ui.screens.CollectionViewModel
import com.example.ui.screens.DatabaseGateViewModel
import com.example.ui.screens.DatabaseRequiredScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.ScannerViewModel
import com.example.ui.screens.SetsScreen
import com.example.ui.screens.SetsViewModel
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.SettingsViewModel
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.PokeVaultTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        val appContainer = (application as PokeVaultApp).container

        setContent {
            PokeVaultTheme {
                PokeVaultRoot(container = appContainer)
            }
        }
    }
}

@Composable
private fun PokeVaultRoot(container: AppContainer) {
    val isDatabaseReady by container.repository.isDatabaseReady
        .collectAsStateWithLifecycle(initialValue = null)

    when (isDatabaseReady) {
        null -> {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(ObsidianBg),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(color = CyanAccent)
            }
        }

        false -> {
            val gateVm: DatabaseGateViewModel = viewModel(
                factory = DatabaseGateViewModel.Factory(container.repository)
            )
            DatabaseRequiredScreen(viewModel = gateVm)
        }

        true -> {
            PokeVaultUnlockedContent(container = container)
        }
    }
}

@Composable
private fun PokeVaultUnlockedContent(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val navigateTab: (String) -> Unit = { route ->
        if (currentRoute != route) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }
    }

    val openSettings: () -> Unit = {
        if (currentRoute != Routes.SETTINGS) {
            navController.navigate(Routes.SETTINGS) {
                launchSingleTop = true
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        NavHost(
            navController = navController,
            startDestination = Routes.COLLECTION,
            modifier = Modifier.fillMaxSize()
        ) {
            composable(Routes.COLLECTION) {
                val vm: CollectionViewModel = viewModel(
                    factory = CollectionViewModel.Factory(container.repository)
                )
                CollectionScreen(
                    viewModel = vm,
                    onNavigateToSearch = { navigateTab(Routes.SETS) },
                    onNavigateToScanner = { navigateTab(Routes.SCANNER) },
                    onNavigateToSettings = openSettings
                )
            }

            composable(Routes.SETS) {
                val vm: SetsViewModel = viewModel(
                    factory = SetsViewModel.Factory(container.repository)
                )
                SetsScreen(
                    viewModel = vm,
                    onNavigateToSettings = openSettings
                )
            }

            composable(Routes.SCANNER) {
                val vm: ScannerViewModel = viewModel(
                    factory = ScannerViewModel.Factory(container.repository)
                )
                ScannerScreen(
                    viewModel = vm,
                    onNavigateToSettings = openSettings
                )
            }

            composable(Routes.CHART) {
                val vm: ChartViewModel = viewModel(
                    factory = ChartViewModel.Factory(container.repository)
                )
                ChartScreen(
                    viewModel = vm,
                    onNavigateToSettings = openSettings
                )
            }

            composable(Routes.SETTINGS) {
                val vm: SettingsViewModel = viewModel(
                    factory = SettingsViewModel.Factory(container.repository)
                )
                SettingsScreen(
                    viewModel = vm,
                    onBack = { navController.popBackStack() }
                )
            }
        }

        if (currentRoute != Routes.SETTINGS) {
            FloatingVaultNavBar(
                currentRoute = currentRoute,
                onNavigate = navigateTab,
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}
