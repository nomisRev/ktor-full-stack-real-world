package org.jetbrains.nav

import androidx.compose.foundation.layout.padding
import androidx.compose.material.BottomNavigation
import androidx.compose.material.BottomNavigationDefaults
import androidx.compose.material.BottomNavigationItem
import androidx.compose.material.Icon
import androidx.compose.material.Scaffold
import androidx.compose.material.SnackbarDuration
import androidx.compose.material.Text
import androidx.compose.material.rememberScaffoldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import kotlinx.coroutines.launch
import org.jetbrains.AppGraph
import org.jetbrains.auth.LoginContent
import org.jetbrains.auth.LoginUiState
import org.jetbrains.auth.LoginViewModel
import org.jetbrains.auth.RegisterContent
import org.jetbrains.auth.RegisterUiState
import org.jetbrains.auth.RegisterViewModel
import org.jetbrains.detail.ArticleDetailContent
import org.jetbrains.detail.ArticleDetailViewModel
import org.jetbrains.feed.FeedContent
import org.jetbrains.feed.FeedViewModel
import org.jetbrains.home.ArticleListContent
import org.jetbrains.home.ArticleListViewModel
import org.jetbrains.profile.ProfileContent
import org.jetbrains.profile.ProfileViewModel
import kotlin.reflect.typeOf

@Composable
fun RealWorldNavHost(graph: AppGraph, startupWarning: String? = null) {
    val client = graph.client
    val authRepository = graph.authRepository

    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val isAuthenticated by authRepository.isAuthenticated.collectAsState()
    var selectedTab by remember { mutableStateOf(0) }

    val scaffoldState = rememberScaffoldState()
    LaunchedEffect(startupWarning) {
        if (startupWarning != null) {
            scaffoldState.snackbarHostState.showSnackbar(startupWarning, duration = SnackbarDuration.Long)
        }
    }

    // After login or registration, go to the article list and drop the auth screens from the back stack.
    val navigateHomeAfterAuth = {
        selectedTab = 0
        navController.navigate(ArticleListContent) {
            popUpTo(ArticleListContent) {
                inclusive = true
            }
        }
    }

    Scaffold(
        scaffoldState = scaffoldState,
        bottomBar = {
            if (isAuthenticated) {
                BottomNavigation(windowInsets = BottomNavigationDefaults.windowInsets) {
                    BottomNavigationItem(
                        icon = { Icon(Icons.Default.Home, contentDescription = "Articles") },
                        label = { Text("Articles") },
                        selected = selectedTab == 0,
                        onClick = {
                            selectedTab = 0
                            navController.navigate(ArticleListContent) {
                                popUpTo(ArticleListContent) {
                                    inclusive = true
                                }
                            }
                        }
                    )
                    BottomNavigationItem(
                        icon = { Icon(Icons.AutoMirrored.Filled.List, contentDescription = "Feed") },
                        label = { Text("Feed") },
                        selected = selectedTab == 1,
                        onClick = {
                            selectedTab = 1
                            navController.navigate(FeedContent) {
                                popUpTo(ArticleListContent) {
                                    inclusive = false
                                }
                            }
                        }
                    )
                    BottomNavigationItem(
                        icon = { Icon(Icons.Default.Person, contentDescription = "Profile") },
                        label = { Text("Profile") },
                        selected = selectedTab == 2,
                        onClick = {
                            selectedTab = 2
                            navController.navigate(ProfileContent) {
                                popUpTo(ArticleListContent) {
                                    inclusive = false
                                }
                            }
                        }
                    )
                }
            }
        }
    ) { innerPadding ->
        NavHost(
            navController, 
            ArticleListContent,
            Modifier.padding(innerPadding)
        ) {
            // Each destination creates its view model, which lives as long as its back stack entry.
            composable<LoginContent> {
                val loginViewModel = viewModel { LoginViewModel(client, authRepository) }
                val uiState by loginViewModel.uiState.collectAsState()
                LaunchedEffect(uiState) {
                    if (uiState is LoginUiState.Success) navigateHomeAfterAuth()
                }
                LoginContent(
                    uiState = uiState,
                    onLogin = loginViewModel::login,
                    onNavigateToRegister = {
                        navController.navigate(RegisterContent)
                    }
                )
            }

            composable<RegisterContent> {
                val registerViewModel = viewModel { RegisterViewModel(client, authRepository) }
                val uiState by registerViewModel.uiState.collectAsState()
                LaunchedEffect(uiState) {
                    if (uiState is RegisterUiState.Success) navigateHomeAfterAuth()
                }
                RegisterContent(
                    uiState = uiState,
                    onRegister = registerViewModel::register,
                    onNavigateToLogin = {
                        navController.popBackStack()
                    }
                )
            }

            composable<ArticleListContent> {
                val listViewModel = viewModel { ArticleListViewModel(client) }
                val uiState by listViewModel.uiState.collectAsState()

                LaunchedEffect(Unit) {
                    listViewModel.loadArticles()
                }

                ArticleListContent(
                    uiState = uiState,
                    onRefresh = listViewModel::loadArticles,
                    onArticleClick = { article ->
                        navController.navigate(ArticleDetail(article.slug))
                    },
                    isAuthenticated = isAuthenticated,
                    onLoginClick = {
                        navController.navigate(LoginContent)
                    }
                )
            }

            composable<ArticleDetail>(typeMap = mapOf(typeOf<Slug>() to SlugNavType)) { backStackEntry: NavBackStackEntry ->
                val slug = backStackEntry.toRoute<ArticleDetail>().slug
                val detailViewModel = viewModel { ArticleDetailViewModel(client) }
                val uiState by detailViewModel.uiState.collectAsState()

                LaunchedEffect(slug) {
                    detailViewModel.loadArticle(slug)
                }

                ArticleDetailContent(uiState = uiState, onBackClick = navController::popBackStack)
            }

            composable<FeedContent> {
                val feedViewModel = viewModel { FeedViewModel(client) }
                val uiState by feedViewModel.uiState.collectAsState()

                LaunchedEffect(Unit) {
                    feedViewModel.loadFeed()
                }

                FeedContent(
                    uiState = uiState,
                    onRefresh = feedViewModel::loadFeed,
                    onArticleClick = { article ->
                        navController.navigate(ArticleDetail(article.slug))
                    }
                )
            }

            composable<ProfileContent> {
                val profileViewModel = viewModel { ProfileViewModel(client) }
                val uiState by profileViewModel.uiState.collectAsState()

                LaunchedEffect(Unit) {
                    profileViewModel.loadProfile()
                }

                ProfileContent(
                    uiState = uiState,
                    onRefresh = profileViewModel::loadProfile,
                    onLogout = {
                        // Not the scope of the profile view model: leaving this destination would cancel it.
                        scope.launch {
                            authRepository.clearToken()
                            selectedTab = 0
                            navController.navigate(ArticleListContent) {
                                popUpTo(ArticleListContent) {
                                    inclusive = true
                                }
                            }
                        }
                    }
                )
            }
        }
    }
}
