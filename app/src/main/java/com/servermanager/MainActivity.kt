package com.servermanager

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.servermanager.ui.screens.AddEditServerScreen
import com.servermanager.ui.screens.DashboardScreen
import com.servermanager.ui.screens.ServerListScreen
import com.servermanager.ui.screens.TerminalScreen
import com.servermanager.ui.theme.ServerManagerTheme
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ServerManagerTheme {
                ServerManagerNavGraph()
            }
        }
    }
}

// Маршруты навигации
object Routes {
    const val SERVER_LIST = "server_list"
    const val ADD_SERVER = "add_server"
    const val EDIT_SERVER = "edit_server/{serverId}"
    const val DASHBOARD = "dashboard/{serverId}"
    const val TERMINAL = "terminal/{serverId}/{serverName}"

    fun dashboard(serverId: String) = "dashboard/$serverId"
    fun terminal(serverId: String, serverName: String) = "terminal/$serverId/$serverName"
    fun editServer(serverId: String) = "edit_server/$serverId"
}

@Composable
fun ServerManagerNavGraph() {
    val navController = rememberNavController()
    val animDuration = 300

    NavHost(
        navController = navController,
        startDestination = Routes.SERVER_LIST,
        modifier = Modifier.fillMaxSize(),
        enterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(animDuration)
            ) + fadeIn(animationSpec = tween(animDuration))
        },
        exitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Left,
                animationSpec = tween(animDuration)
            ) + fadeOut(animationSpec = tween(animDuration))
        },
        popEnterTransition = {
            slideIntoContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(animDuration)
            ) + fadeIn(animationSpec = tween(animDuration))
        },
        popExitTransition = {
            slideOutOfContainer(
                AnimatedContentTransitionScope.SlideDirection.Right,
                animationSpec = tween(animDuration)
            ) + fadeOut(animationSpec = tween(animDuration))
        }
    ) {
        composable(Routes.SERVER_LIST) {
            ServerListScreen(
                onServerClick = { serverId ->
                    navController.navigate(Routes.dashboard(serverId))
                },
                onAddServer = {
                    navController.navigate(Routes.ADD_SERVER)
                }
            )
        }

        composable(Routes.ADD_SERVER) {
            AddEditServerScreen(
                existingServer = null,
                onSave = { server ->
                    val app = navController.context.applicationContext as ServerManagerApp
                    MainScope().launch {
                        app.repository.saveServer(server)
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.EDIT_SERVER,
            arguments = listOf(navArgument("serverId") { type = NavType.StringType })
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId") ?: return@composable
            val app = navController.context.applicationContext as ServerManagerApp
            val server = runBlocking {
                app.repository.getServer(serverId)
            }

            AddEditServerScreen(
                existingServer = server,
                onSave = { updatedServer ->
                    MainScope().launch {
                        app.repository.saveServer(updatedServer)
                        navController.popBackStack()
                    }
                },
                onBack = { navController.popBackStack() }
            )
        }

        composable(
            route = Routes.DASHBOARD,
            arguments = listOf(navArgument("serverId") { type = NavType.StringType })
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId") ?: return@composable
            DashboardScreen(
                serverId = serverId,
                onBack = { navController.popBackStack() },
                onOpenTerminal = { id ->
                    val app = navController.context.applicationContext as ServerManagerApp
                    val server = runBlocking {
                        app.repository.getServer(id)
                    }
                    navController.navigate(Routes.terminal(id, server?.name ?: "Сервер"))
                }
            )
        }

        composable(
            route = Routes.TERMINAL,
            arguments = listOf(
                navArgument("serverId") { type = NavType.StringType },
                navArgument("serverName") { type = NavType.StringType }
            )
        ) { backStackEntry ->
            val serverId = backStackEntry.arguments?.getString("serverId") ?: return@composable
            val serverName = backStackEntry.arguments?.getString("serverName") ?: "Сервер"
            TerminalScreen(
                serverId = serverId,
                serverName = serverName,
                onBack = { navController.popBackStack() }
            )
        }
    }
}