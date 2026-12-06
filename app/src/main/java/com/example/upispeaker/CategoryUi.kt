package com.example.upispeaker

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.outlined.TrendingUp
import androidx.compose.material.icons.outlined.BusinessCenter
import androidx.compose.material.icons.outlined.CardGiftcard
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Flight
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.LocalGasStation
import androidx.compose.material.icons.outlined.LocalGroceryStore
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShoppingBag
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.upispeaker.data.TransactionCategory

fun categoryIcon(category: TransactionCategory): ImageVector = when (category) {
    TransactionCategory.MONEY_TRANSFER -> Icons.Outlined.SwapHoriz
    TransactionCategory.INSURANCE -> Icons.Outlined.Shield
    TransactionCategory.BILL_PAYMENTS -> Icons.AutoMirrored.Outlined.ReceiptLong
    TransactionCategory.FOOD -> Icons.Outlined.Restaurant
    TransactionCategory.SHOPPING -> Icons.Outlined.ShoppingBag
    TransactionCategory.GROCERIES -> Icons.Outlined.LocalGroceryStore
    TransactionCategory.FUEL -> Icons.Outlined.LocalGasStation
    TransactionCategory.MISCELLANEOUS -> Icons.Outlined.Category
    TransactionCategory.ENTERTAINMENT -> Icons.Outlined.Movie
    TransactionCategory.INVESTMENT -> Icons.AutoMirrored.Outlined.TrendingUp
    TransactionCategory.BUSINESS_EXPENSE -> Icons.Outlined.BusinessCenter
    TransactionCategory.CASHBACK -> Icons.Outlined.CardGiftcard
    TransactionCategory.SERVICES -> Icons.Outlined.Handyman
    TransactionCategory.TRAVEL -> Icons.Outlined.Flight
}
