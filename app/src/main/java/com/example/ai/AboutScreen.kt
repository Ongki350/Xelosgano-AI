package com.example.ai

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.BuildConfig

private data class AboutFeatureItem(
    val emoji: String,
    val title: String,
    val description: String,
    val accent: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit
) {
    BackHandler { onBack() }

    val features = listOf(
        AboutFeatureItem(
            emoji = "🧠",
            title = "AI Utama (Llama.cpp)",
            description = "Chat offline menggunakan model GGUF (.gguf). Pilih model di Pengaturan Model.",
            accent = CyberNeonCyan
        ),
        AboutFeatureItem(
            emoji = "⚡",
            title = "Turbo Mode",
            description = "Meningkatkan performa CPU (memerlukan Root).",
            accent = CyberNeonAmber
        ),
        AboutFeatureItem(
            emoji = "🤖",
            title = "Root Agent",
            description = "AI dapat mengeksekusi perintah shell (Termux/Android) secara otomatis. Aktifkan di menu Chat.",
            accent = CyberNeonGreen
        ),
        AboutFeatureItem(
            emoji = "🎨",
            title = "Rule-Based AI",
            description = "Memuat file tanya-jawab (JSON) yang di-rename menjadi .gguf untuk jawaban instan.",
            accent = CyberNeonMagenta
        ),
        AboutFeatureItem(
            emoji = "🧪",
            title = "Kotensor (AI Training)",
            description = "Melatih model AI dari nol (Pre-training) dan Fine-tuning (ChatML) langsung di HP. Buka via Pengaturan Lanjutan -> Kotensor.",
            accent = CyberNeonPurple
        ),
        AboutFeatureItem(
            emoji = "☁️",
            title = "Cloud AI",
            description = "Menghubungkan ke OpenRouter (butuh API Key).",
            accent = CyberNeonCyan
        ),
        AboutFeatureItem(
            emoji = "🌐",
            title = "Shared Room",
            description = "Server HTTP lokal untuk chat via browser.",
            accent = CyberNeonGreen
        ),
        AboutFeatureItem(
            emoji = "🌍",
            title = "Offline Translator",
            description = "Menerjemahkan bahasa tanpa internet.",
            accent = CyberNeonAmber
        ),
        AboutFeatureItem(
            emoji = "🎵",
            title = "Music Generator",
            description = "Membuat musik (FM Synthesis) via perintah AI.",
            accent = CyberNeonMagenta
        ),
        AboutFeatureItem(
            emoji = "👁️",
            title = "Vision",
            description = "Membaca gambar (jika model VLM didukung).",
            accent = CyberNeonCyan
        )
    )

    val tips = listOf(
        "Gunakan HP dengan RAM minimal 4GB untuk performa terbaik.",
        "Melatih AI (Kotensor) dapat menguras baterai dan membuat HP panas. Pastikan HP tercharge.",
        "Selalu backup data penting sebelum melakukan eksperimen."
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        CyberDarkBase,
                        Color(0xFF0B1120),
                        Color(0xFF060912)
                    )
                )
            )
            .testTag("about_screen_root")
    ) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = Color.Transparent,
            topBar = {
                TopAppBar(
                    navigationIcon = {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier.testTag("about_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Kembali",
                                tint = CyberNeonCyan
                            )
                        }
                    },
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = CyberNeonCyan,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "About & Panduan",
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.Bold,
                                    fontFamily = FontFamily.Monospace,
                                    letterSpacing = 0.5.sp
                                ),
                                color = Color.White
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = Color(0xEE070B14),
                        titleContentColor = Color.White
                    )
                )
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .testTag("about_scroll_list"),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Bagian 1: Tentang Xelosgano AI
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 680.dp)
                            .testTag("about_section_overview"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
                        border = BorderStroke(
                            1.dp,
                            Brush.linearGradient(listOf(CyberNeonCyan, CyberNeonMagenta))
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(
                                            Brush.linearGradient(
                                                listOf(
                                                    CyberNeonCyan.copy(alpha = 0.25f),
                                                    CyberNeonPurple.copy(alpha = 0.35f)
                                                )
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AutoAwesome,
                                        contentDescription = null,
                                        tint = CyberNeonCyan,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Xelosgano AI",
                                        style = MaterialTheme.typography.titleLarge.copy(
                                            fontWeight = FontWeight.ExtraBold,
                                            fontFamily = FontFamily.Monospace
                                        ),
                                        color = Color.White
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = CyberNeonCyan.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, CyberBorderCyan)
                                        ) {
                                            Text(
                                                text = "v${BuildConfig.VERSION_NAME}",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = FontFamily.Monospace,
                                                    fontWeight = FontWeight.Bold
                                                ),
                                                color = CyberNeonCyan,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = CyberNeonMagenta.copy(alpha = 0.16f),
                                            border = BorderStroke(1.dp, CyberBorderMagenta)
                                        ) {
                                            Text(
                                                text = "Pembuat: Ongki",
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontWeight = FontWeight.SemiBold
                                                ),
                                                color = CyberNeonMagenta,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0x3300F0FF))

                            Text(
                                text = "Xelosgano AI adalah asisten AI lokal (offline) berbasis Android yang dirancang sebagai sistem operasi mini dengan fitur canggih.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 22.sp
                                ),
                                color = Color.White.copy(alpha = 0.9f)
                            )
                            Text(
                                text = "Xelosgano berasal dari kata 'Xelos' (masa depan/asing) dan 'Gano' (pengetahuan), yang berarti 'Pengetahuan Masa Depan'.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 22.sp
                                ),
                                color = CyberNeonCyan.copy(alpha = 0.9f),
                                modifier = Modifier.testTag("about_name_origin_text")
                            )
                        }
                    }
                }

                // Bagian 2: Panduan Fitur Utama
                item {
                    AboutSectionCard(
                        title = "Panduan Fitur Utama",
                        icon = Icons.Default.Memory,
                        accentColor = CyberNeonCyan,
                        borderColor = CyberBorderCyan,
                        modifier = Modifier.testTag("about_section_features")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            features.forEachIndexed { index, item ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = item.accent.copy(alpha = 0.12f),
                                        border = BorderStroke(1.dp, item.accent.copy(alpha = 0.35f)),
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Text(
                                                text = item.emoji,
                                                fontSize = 16.sp
                                            )
                                        }
                                    }
                                    Text(
                                        text = buildAnnotatedString {
                                            withStyle(
                                                SpanStyle(
                                                    color = item.accent,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            ) {
                                                append("${item.title}: ")
                                            }
                                            withStyle(
                                                SpanStyle(
                                                    color = Color.White.copy(alpha = 0.88f)
                                                )
                                            ) {
                                                append(item.description)
                                            }
                                        },
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            lineHeight = 20.sp
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (index < features.lastIndex) {
                                    HorizontalDivider(
                                        color = Color.White.copy(alpha = 0.08f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bagian 3: Tips & Peringatan
                item {
                    AboutSectionCard(
                        title = "Tips & Peringatan",
                        icon = Icons.Default.WarningAmber,
                        accentColor = CyberNeonAmber,
                        borderColor = CyberNeonAmber.copy(alpha = 0.55f),
                        modifier = Modifier.testTag("about_section_tips")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            tips.forEach { tip ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = "•",
                                        color = CyberNeonAmber,
                                        style = MaterialTheme.typography.titleMedium.copy(
                                            fontWeight = FontWeight.Bold
                                        )
                                    )
                                    Text(
                                        text = tip,
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            lineHeight = 20.sp
                                        ),
                                        color = Color.White.copy(alpha = 0.9f),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                // Bagian 4: Kredit & Open Source
                item {
                    AboutSectionCard(
                        title = "Kredit & Open Source",
                        icon = Icons.Default.Code,
                        accentColor = CyberNeonPurple,
                        borderColor = CyberNeonPurple.copy(alpha = 0.55f),
                        modifier = Modifier.testTag("about_section_credits")
                    ) {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Dibangun dengan Llama.cpp, Jetpack Compose, dan Kotensor.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    lineHeight = 20.sp
                                ),
                                color = Color.White.copy(alpha = 0.95f)
                            )
                            Text(
                                text = "Terima kasih kepada komunitas open-source.",
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    lineHeight = 20.sp
                                ),
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AboutSectionCard(
    title: String,
    icon: ImageVector,
    accentColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 680.dp),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = CyberCardBg),
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace
                    ),
                    color = accentColor
                )
            }
            HorizontalDivider(color = accentColor.copy(alpha = 0.22f))
            content()
        }
    }
}
