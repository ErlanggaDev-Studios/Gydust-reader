package id.gydust.reader.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.data.Settings
import id.gydust.reader.data.Theme
import id.gydust.reader.ui.theme.Literata
import id.gydust.reader.ui.theme.LocalGydustColors
import id.gydust.reader.ui.theme.Malam
import id.gydust.reader.ui.theme.Kertas
import id.gydust.reader.ui.theme.SepiaPalette

@Composable
fun SettingsScreen(
    settings: Settings,
    onSettings: (Settings) -> Unit,
) {
    val colors = LocalGydustColors.current
    val context = LocalContext.current
    Column(modifier = Modifier.fillMaxSize()) {
        GydustTopBar(title = "Pengaturan", subtitle = "Tema dan tampilan bacaan")
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp)
                .padding(top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GydustCard(modifier = Modifier.fillMaxWidth()) {
                Text("Nyaman dibaca di HP", fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = colors.text)
                Text(
                    "Tema yang dipilih berlaku untuk Pustaka dan semua layar baca: EPUB, PDF, DOCX, HTML, Markdown, dan TXT.",
                    color = colors.muted,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }

            Column {
                Text(
                    "TAMPILAN",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                GydustCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Tema", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        ThemeSwatch(
                            theme = Theme.LIGHT,
                            label = "Terang",
                            bg = Kertas.bg,
                            ink = Kertas.text,
                            accent = Kertas.accent,
                            selected = settings.theme == Theme.LIGHT,
                            modifier = Modifier.weight(1f),
                            onClick = { onSettings(settings.copy(theme = Theme.LIGHT)) },
                        )
                        ThemeSwatch(
                            theme = Theme.SEPIA,
                            label = "Sepia",
                            bg = SepiaPalette.bg,
                            ink = SepiaPalette.text,
                            accent = SepiaPalette.accent,
                            selected = settings.theme == Theme.SEPIA,
                            modifier = Modifier.weight(1f),
                            onClick = { onSettings(settings.copy(theme = Theme.SEPIA)) },
                        )
                        ThemeSwatch(
                            theme = Theme.DARK,
                            label = "Gelap",
                            bg = Malam.bg,
                            ink = Malam.text,
                            accent = Malam.accent,
                            selected = settings.theme == Theme.DARK,
                            modifier = Modifier.weight(1f),
                            onClick = { onSettings(settings.copy(theme = Theme.DARK)) },
                        )
                    }
                    Text(
                        "Terang dan sepia cocok untuk siang, gelap untuk malam.",
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 8.dp),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp)
                            .height(1.dp)
                            .background(colors.border),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                            Text("Ukuran huruf bacaan", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text("Berlaku untuk teks dan EPUB.", color = colors.muted, fontSize = 11.5.sp, modifier = Modifier.padding(top = 2.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surface2)
                                .border(1.dp, colors.border, CircleShape)
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                        ) {
                            StepText(
                                text = "A−",
                                enabled = settings.fontSize > ReaderStore.FONT_MIN,
                                onClick = { onSettings(settings.copy(fontSize = (settings.fontSize - ReaderStore.FONT_STEP).coerceAtLeast(ReaderStore.FONT_MIN))) },
                            )
                            Text(
                                "${settings.fontSize}%",
                                color = colors.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            StepText(
                                text = "A+",
                                enabled = settings.fontSize < ReaderStore.FONT_MAX,
                                onClick = { onSettings(settings.copy(fontSize = (settings.fontSize + ReaderStore.FONT_STEP).coerceAtMost(ReaderStore.FONT_MAX))) },
                            )
                        }
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp)
                            .height(1.dp)
                            .background(colors.border),
                    )

                    Text("Huruf bacaan", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Semua font Gydust sudah tersimpan di aplikasi. Berlaku untuk teks dan EPUB.",
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                    ReaderFontPicker(
                        selectedKey = settings.fontFamily,
                        onSelect = { key -> onSettings(settings.copy(fontFamily = key)) },
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    )
                }
            }

            Column {
                Text(
                    "TENTANG",
                    color = colors.muted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp,
                    modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
                )
                GydustCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "Gydust Reader menyimpan buku, posisi baca, dan pengaturan di perangkat ini. Bila kamu masuk dengan Google di menu Sambungkan, Reader juga menarik backup Gydust dari Google Drive (hanya membaca).",
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                    )
                    Text(
                        "Huruf bacaan: ${id.gydust.reader.data.FontCatalog.fonts.size} font Gydust (bawaan + 5 paket) tersimpan di aplikasi. Ikon: Lucide, sama seperti Gydust.",
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 16.dp)
                            .height(1.dp)
                            .background(colors.border),
                    )

                    Text("Dukung Gydust", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                    Text(
                        "Gydust tetap gratis tanpa iklan. Kalau mau, kamu bisa memberi dukungan lewat Trakteer.",
                        color = colors.muted,
                        fontSize = 13.sp,
                        lineHeight = 20.sp,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 12.dp)
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse("https://trakteer.id/erlanggadev-studio/tip?open=true")),
                                    )
                                }
                            }
                            .padding(horizontal = 18.dp, vertical = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "Buka Trakteer",
                            color = colors.onAccent,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.5.sp,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThemeSwatch(
    theme: Theme,
    label: String,
    bg: Color,
    ink: Color,
    accent: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = LocalGydustColors.current
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(bg)
                .border(
                    if (selected) 2.dp else 1.dp,
                    if (selected) colors.accent else colors.border,
                    RoundedCornerShape(9.dp),
                )
                .padding(horizontal = 10.dp, vertical = 11.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(Modifier.fillMaxWidth(0.85f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha = 0.85f)))
            Box(Modifier.fillMaxWidth(0.55f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(accent))
            Box(Modifier.fillMaxWidth(0.7f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(ink.copy(alpha = 0.42f)))
        }
        Text(
            label,
            color = if (selected) colors.accent else colors.text,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 12.5.sp,
            modifier = Modifier.padding(top = 7.dp),
        )
    }
}

@Composable
private fun StepText(text: String, enabled: Boolean, onClick: () -> Unit) {
    val colors = LocalGydustColors.current
    Text(
        text = text,
        color = if (enabled) colors.text else colors.muted.copy(alpha = 0.4f),
        fontSize = 13.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        softWrap = false,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
}
