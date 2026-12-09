package com.clemarfolly.tkhiloader.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("player", "Player", Icons.Filled.PlayCircle),
    Tab("library", "Biblioteca", Icons.Filled.Folder),
    Tab("servers", "Servidores", Icons.Filled.Dns),
    Tab("share", "Upload Wi-Fi", Icons.Filled.Wifi),
)

fun NavHostController.goTab(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
fun TkHiLoaderApp() {
    val vm: MainViewModel = viewModel()
    val nav = rememberNavController()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            NavigationBar {
                tabs.forEach { tab ->
                    val selected = route == tab.route || (tab.route == "servers" && route?.startsWith("browse") == true)
                    NavigationBarItem(
                        selected = selected,
                        onClick = { nav.goTab(tab.route) },
                        icon = { Icon(tab.icon, null) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { inner ->
        NavHost(nav, startDestination = "player", modifier = Modifier.padding(bottom = inner.calculateBottomPadding())) {
            composable("player") {
                PlayerScreen(vm, onOpenLibrary = { nav.goTab("library") }, onOpenServers = { nav.goTab("servers") })
            }
            composable("library") {
                LibraryScreen(vm, onLoaded = { nav.goTab("player") })
            }
            composable("servers") {
                ServersScreen(vm, onBrowse = { nav.navigate("browse/${it.id}") })
            }
            composable("browse/{id}") { entry ->
                val id = entry.arguments?.getString("id").orEmpty()
                BrowserScreen(
                    mainVm = vm,
                    serverId = id,
                    onBack = { nav.popBackStack() },
                    onLoaded = { nav.goTab("player") },
                )
            }
            composable("share") {
                ShareScreen(vm)
            }
        }
    }
}
