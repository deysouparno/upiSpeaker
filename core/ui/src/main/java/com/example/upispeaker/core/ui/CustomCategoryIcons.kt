package com.example.upispeaker.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.DirectionsBus
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.ui.graphics.vector.ImageVector

/** The icon palette offered when creating a custom category. */
val CustomCategoryIconKeys = listOf(
    "cart",
    "food",
    "home",
    "transport",
    "health",
    "education",
    "pet",
    "work"
)

/**
 * Resolves a stored custom-category icon key to a vector.
 *
 * Keys are persisted in the database, so the mapping must stay stable; an unknown key
 * falls back to the generic category icon instead of failing.
 */
fun customCategoryIcon(iconKey: String): ImageVector = when (iconKey) {
    "cart" -> Icons.Rounded.ShoppingCart
    "food" -> Icons.Rounded.Restaurant
    "home" -> Icons.Rounded.Home
    "transport" -> Icons.Rounded.DirectionsBus
    "health" -> Icons.Rounded.MedicalServices
    "education" -> Icons.Rounded.School
    "pet" -> Icons.Rounded.Pets
    "work" -> Icons.Rounded.Handyman
    else -> Icons.Rounded.Category
}
