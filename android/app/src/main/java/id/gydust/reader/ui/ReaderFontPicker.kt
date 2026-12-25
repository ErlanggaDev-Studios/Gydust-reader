package id.gydust.reader.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gydust.reader.data.FontCatalog
import id.gydust.reader.data.ReaderFont
import id.gydust.reader.ui.theme.LocalGydustColors

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberFontFamily(font: ReaderFont): FontFamily {
    val assets = LocalContext.current.assets
    return remember(font.key) {
        val fonts = mutableListOf(
            Font("fonts/${font.key}-regular.ttf", assets, FontWeight.Normal, FontStyle.Normal),
        )
        if (font.hasBold) {
            fonts.add(Font("fonts/${font.key}-bold.ttf", assets, FontWeight.Bold, FontStyle.Normal))
        }
        if (font.hasItalic) {
            fonts.add(Font("fonts/${font.key}-italic.ttf", assets, FontWeight.Normal, FontStyle.Italic))
        }
        FontFamily(fonts)
    }
}

/** Pemilih huruf bacaan: semua font bawaan + paket Gydust, dikelompokkan per paket. */
@Composable
fun ReaderFontPicker(
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    showPackLabels: Boolean = true,
) {
    val colors = LocalGydustColors.current
    val selected = FontCatalog.byKey(selectedKey).key
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(if (compact) 7.dp else 11.dp)) {
        for (pack in FontCatalog.packs) {
            val fonts = FontCatalog.fonts.filter { it.pack == pack.first }
            if (fonts.isEmpty()) continue
            Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (showPackLabels) {
                    Text(
                        pack.second.uppercase(),
                        color = colors.muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp,
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    for (font in fonts) {
                        val active = font.key == selected
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (active) colors.accentSoft else colors.surface2)
                                .border(
                                    1.dp,
                                    if (active) colors.accent else colors.border,
                                    RoundedCornerShape(10.dp),
                                )
                                .clickable { onSelect(font.key) }
                                .padding(horizontal = if (compact) 10.dp else 12.dp, vertical = if (compact) 7.dp else 8.dp),
                        ) {
                            Text(
                                font.label,
                                color = if (active) colors.accent else colors.text,
                                fontFamily = rememberFontFamily(font),
                                fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                fontSize = if (compact) 13.sp else 14.sp,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
