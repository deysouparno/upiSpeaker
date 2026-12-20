package com.example.upispeaker.core.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination

/** Subtle horizontal push for in-app pages: forward enters from the right. */
fun defaultEnterTransition(): EnterTransition =
    slideInHorizontally(animationSpec = tween(220)) { it / 6 } + fadeIn(tween(220))

fun defaultExitTransition(): ExitTransition =
    slideOutHorizontally(animationSpec = tween(220)) { -it / 6 } + fadeOut(tween(220))

/** Reverse slide when popping: the previous page returns from the left. */
fun defaultPopEnterTransition(): EnterTransition =
    slideInHorizontally(animationSpec = tween(220)) { -it / 6 } + fadeIn(tween(220))

fun defaultPopExitTransition(): ExitTransition =
    slideOutHorizontally(animationSpec = tween(220)) { it / 6 } + fadeOut(tween(220))

/** Vertical slide for full-screen inspectors and overlays. */
fun modalEnterTransition(): EnterTransition =
    slideInVertically(animationSpec = tween(260)) { it } + fadeIn(tween(260))

fun modalExitTransition(): ExitTransition =
    slideOutVertically(animationSpec = tween(220)) { it } + fadeOut(tween(220))

/**
 * Switches a bottom-bar tab without stacking destinations.
 *
 * The start destination is popped and saved, so each tab keeps its own back stack and
 * scroll state, and re-tapping a tab never builds a second copy of it.
 */
fun <T : Any> NavController.navigateToTab(route: T) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
