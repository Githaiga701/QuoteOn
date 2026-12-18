package app.marginalia.reader.ui.navigation

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoStories
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import app.marginalia.reader.domain.model.Tag
import app.marginalia.reader.ui.detail.QuoteDetailScreen
import app.marginalia.reader.ui.discover.DiscoverScreen
import app.marginalia.reader.ui.explore.AuthorScreen
import app.marginalia.reader.ui.explore.CollectionScreen
import app.marginalia.reader.ui.explore.ExploreScreen
import app.marginalia.reader.ui.explore.TagScreen
import app.marginalia.reader.ui.onboarding.OnboardingScreen
import app.marginalia.reader.ui.profile.ProfileScreen
import app.marginalia.reader.ui.report.ReportScreen
import app.marginalia.reader.ui.saved.SavedScreen
import app.marginalia.reader.ui.search.SearchScreen
import kotlinx.serialization.Serializable
import kotlin.reflect.KClass

@Serializable data class OnboardingRoute(val revisit: Boolean = false)
@Serializable data object DiscoverRoute
@Serializable data object ExploreRoute
@Serializable data object SavedRoute
@Serializable data object ProfileRoute
@Serializable data object SearchRoute
@Serializable data class QuoteDetailRoute(val quoteId: String)
@Serializable data class AuthorRoute(val authorId: String)
@Serializable data class TagRoute(val tagId: String)
@Serializable data class CollectionRoute(val collectionId: String)
@Serializable data class ReportRoute(val quoteId: String)

private enum class TopLevel(val route: Any, val routeClass: KClass<*>, val label: String, val icon: ImageVector) {
    DISCOVER(DiscoverRoute, DiscoverRoute::class, "Discover", Icons.Outlined.AutoStories),
    EXPLORE(ExploreRoute, ExploreRoute::class, "Explore", Icons.Outlined.Explore),
    SAVED(SavedRoute, SavedRoute::class, "Saved", Icons.Outlined.Bookmarks),
    PROFILE(ProfileRoute, ProfileRoute::class, "Profile", Icons.Outlined.Person),
}

private fun NavDestination?.isIn(tab: TopLevel): Boolean =
    this?.hierarchy?.any { it.hasRoute(tab.routeClass) } == true

private fun NavHostController.navigateToTab(tab: TopLevel) = navigate(tab.route) {
    // Discover is always the root once onboarding is done; each tab keeps its own back stack.
    popUpTo<DiscoverRoute> { saveState = true }
    launchSingleTop = true
    restoreState = true
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MarginaliaRoot(startWithOnboarding: Boolean) {
    val navController = rememberNavController()
    val start: Any = remember { if (startWithOnboarding) OnboardingRoute(revisit = false) else DiscoverRoute }
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val showBottomBar = TopLevel.entries.any { destination.isIn(it) }

    val openQuote: (String) -> Unit = { navController.navigate(QuoteDetailRoute(it)) }
    val openAuthor: (String) -> Unit = { navController.navigate(AuthorRoute(it)) }
    val openTag: (Tag) -> Unit = { navController.navigate(TagRoute(it.id)) }
    val back: () -> Unit = { navController.popBackStack() }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevel.entries.forEach { tab ->
                        NavigationBarItem(
                            selected = destination.isIn(tab),
                            onClick = { navController.navigateToTab(tab) },
                            icon = { Icon(tab.icon, contentDescription = null) },
                            label = { Text(tab.label) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = start,
            modifier = Modifier
                .padding(bottom = padding.calculateBottomPadding())
                .consumeWindowInsets(padding),
        ) {
            composable<OnboardingRoute> { entry ->
                val route = entry.toRoute<OnboardingRoute>()
                OnboardingScreen(onFinished = {
                    if (route.revisit) {
                        navController.popBackStack()
                    } else {
                        navController.navigate(DiscoverRoute) { popUpTo<OnboardingRoute> { inclusive = true } }
                    }
                })
            }
            composable<DiscoverRoute> {
                DiscoverScreen(onOpenQuote = openQuote, onSearch = { navController.navigate(SearchRoute) })
            }
            composable<ExploreRoute> {
                ExploreScreen(
                    onSearch = { navController.navigate(SearchRoute) },
                    onOpenAuthor = openAuthor,
                    onOpenTag = openTag,
                    onOpenCollection = { navController.navigate(CollectionRoute(it)) },
                )
            }
            composable<SavedRoute> { SavedScreen(onOpenQuote = openQuote) }
            composable<ProfileRoute> {
                ProfileScreen(onEditInterests = { navController.navigate(OnboardingRoute(revisit = true)) })
            }
            composable<SearchRoute> {
                SearchScreen(onBack = back, onOpenQuote = openQuote, onOpenAuthor = openAuthor, onOpenTag = openTag)
            }
            composable<QuoteDetailRoute> { entry ->
                QuoteDetailScreen(
                    quoteId = entry.toRoute<QuoteDetailRoute>().quoteId,
                    onBack = back,
                    onOpenQuote = openQuote,
                    onOpenAuthor = openAuthor,
                    onOpenTag = openTag,
                    onReport = { navController.navigate(ReportRoute(it)) },
                )
            }
            composable<AuthorRoute> { entry ->
                AuthorScreen(authorId = entry.toRoute<AuthorRoute>().authorId, onBack = back, onOpenQuote = openQuote)
            }
            composable<TagRoute> { entry ->
                TagScreen(tagId = entry.toRoute<TagRoute>().tagId, onBack = back, onOpenQuote = openQuote, onOpenTag = openTag)
            }
            composable<CollectionRoute> { entry ->
                CollectionScreen(collectionId = entry.toRoute<CollectionRoute>().collectionId, onBack = back, onOpenQuote = openQuote)
            }
            composable<ReportRoute> { entry ->
                ReportScreen(quoteId = entry.toRoute<ReportRoute>().quoteId, onBack = back)
            }
        }
    }
}
