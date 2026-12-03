package com.lifetools.tripexpenses

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.math.BigInteger

@Composable
internal fun LedgerGlyph(@DrawableRes icon: Int, size: Dp = 22.dp) {
    Icon(painterResource(icon), contentDescription = null, modifier = Modifier.size(size))
}

@Composable
internal fun LedgerMark(@DrawableRes icon: Int, size: Dp = 36.dp) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Box(Modifier.size(size), contentAlignment = Alignment.Center) {
            LedgerGlyph(icon, size * 0.58f)
        }
    }
}

@Composable
internal fun DialogHeading(title: String, @DrawableRes icon: Int) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LedgerMark(icon)
        Text(title, style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
internal fun categoryAccent(categoryKey: String, custom: CustomCategory? = null): Color {
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.35f
    return when (CategoryIcon.forCategory(categoryKey, custom).color) {
        Category.FOOD -> if (dark) Color(0xFFFFAB8D) else Color(0xFFA84A35)
        Category.LODGING -> if (dark) Color(0xFF9AD3AC) else Color(0xFF2D684A)
        Category.TRANSPORT -> if (dark) Color(0xFF8DD1DE) else Color(0xFF2D6878)
        Category.ACTIVITIES -> if (dark) Color(0xFFD5B0EB) else Color(0xFF785391)
        Category.SHOPPING -> if (dark) Color(0xFFF1C578) else Color(0xFF946223)
        Category.OTHER -> if (dark) Color(0xFFBFC9D3) else Color(0xFF606B78)
    }
}

@Composable
internal fun paymentSourceAccent(sourceType: String?): Color = categoryAccent(
    when (sourceType) {
        PaymentSource.CREDIT -> Category.ACTIVITIES.key
        PaymentSource.DEBIT -> Category.TRANSPORT.key
        PaymentSource.CASH -> Category.LODGING.key
        PaymentSource.OTHER -> Category.SHOPPING.key
        else -> Category.OTHER.key
    },
)

@Composable
internal fun CategoryBadge(categoryKey: String, size: Dp = 42.dp, custom: CustomCategory? = null) {
    val icon = CategoryIcon.forCategory(categoryKey, custom).drawable
    val foreground = categoryAccent(categoryKey, custom)
    val background = foreground.copy(alpha = 0.15f).compositeOver(MaterialTheme.colorScheme.surface)
    Box(
        Modifier.size(size).background(background, MaterialTheme.shapes.medium),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(icon), contentDescription = null, tint = foreground, modifier = Modifier.size(size * 0.51f))
    }
}

@Composable
internal fun LedgerSummary(
    label: String,
    amounts: List<Pair<String, BigInteger>>,
    count: Int,
    compact: Boolean = false,
    budget: String? = null,
    editTrip: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.35f
    val background = if (dark) colors.primaryContainer else colors.primary
    val foreground = if (dark) colors.onPrimaryContainer else colors.onPrimary
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val typography = MaterialTheme.typography
    val shape = MaterialTheme.shapes.extraLarge
    val modifier = Modifier.fillMaxWidth()
    val interactive = if (editTrip == null) modifier
        else modifier.clip(shape).clickable(role = Role.Button, onClickLabel = "Edit trip", onClick = editTrip)
    Surface(
        modifier = interactive,
        color = background,
        contentColor = foreground,
        shape = shape,
    ) {
        Box {
            Canvas(Modifier.matchParentSize()) {
                val edge = if (rtl) 0.12f else 0.88f
                val center = Offset(size.width * edge, size.height * 0.82f)
                for (ring in 0..6) {
                    val radius = (25 + ring * 15).dp.toPx()
                    val height = radius * 1.62f
                    drawOval(
                        color = foreground.copy(alpha = 0.13f),
                        topLeft = Offset(center.x - radius, center.y - height / 2),
                        size = Size(radius * 2, height),
                        style = Stroke(1.dp.toPx()),
                    )
                }
            }
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = if (compact) 14.dp else 20.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 7.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(label, style = typography.labelLarge, modifier = Modifier.weight(1f))
                    if (editTrip != null) Text("Edit trip", style = typography.labelMedium)
                }
                for ((currency, total) in amounts) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            Money.displayNumber(total, currency),
                            modifier = Modifier.weight(1f, fill = false),
                            style = (if (compact) typography.headlineLarge else typography.displaySmall)
                                .copy(fontFamily = FontFamily.Serif, fontFeatureSettings = "lnum"),
                        )
                        Surface(
                            modifier = Modifier.widthIn(min = 44.dp),
                            color = foreground.copy(alpha = 0.13f),
                            contentColor = foreground,
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                                Text(currency, style = typography.labelMedium)
                            }
                        }
                    }
                }
                Text("$count ${if (count == 1) "expense" else "expenses"}", style = typography.bodySmall)
                if (budget != null) Text("Trip budget · $budget", style = typography.labelLarge)
            }
        }
    }
}
