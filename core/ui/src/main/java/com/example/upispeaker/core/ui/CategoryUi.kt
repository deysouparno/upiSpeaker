package com.example.upispeaker.core.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.TrendingUp
import androidx.compose.material.icons.rounded.BusinessCenter
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Handyman
import androidx.compose.material.icons.rounded.LocalGasStation
import androidx.compose.material.icons.rounded.LocalGroceryStore
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.upispeaker.core.database.TransactionCategory

fun categoryIcon(category: TransactionCategory): ImageVector = when (category) {
    TransactionCategory.MONEY_TRANSFER -> Icons.Rounded.SwapHoriz
    TransactionCategory.INSURANCE -> Icons.Rounded.Shield
    TransactionCategory.BILL_PAYMENTS -> Icons.AutoMirrored.Rounded.ReceiptLong
    TransactionCategory.FOOD -> Icons.Rounded.Restaurant
    TransactionCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    TransactionCategory.GROCERIES -> Icons.Rounded.LocalGroceryStore
    TransactionCategory.FUEL -> Icons.Rounded.LocalGasStation
    TransactionCategory.MISCELLANEOUS -> Icons.Rounded.Category
    TransactionCategory.ENTERTAINMENT -> Icons.Rounded.Movie
    TransactionCategory.INVESTMENT -> Icons.AutoMirrored.Rounded.TrendingUp
    TransactionCategory.BUSINESS_EXPENSE -> Icons.Rounded.BusinessCenter
    TransactionCategory.CASHBACK -> Icons.Rounded.CardGiftcard
    TransactionCategory.SERVICES -> Icons.Rounded.Handyman
    TransactionCategory.TRAVEL -> Icons.Rounded.Flight
}
