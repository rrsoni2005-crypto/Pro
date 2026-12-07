package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.domain.model.EditorFont
import com.example.domain.model.TextAlignMode
import com.example.domain.model.TextAnimation
import com.example.domain.model.TextProperties
import com.example.domain.model.TimelineClip
import com.example.ui.theme.InterFontFamily
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StudioAmber
import com.example.ui.theme.StudioCoral
import com.example.ui.theme.StudioCyan
import com.example.ui.theme.StudioObsidian
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextEditorScreen(
    existingClip: TimelineClip?,
    defaultStartMs: Long,
    onBack: () -> Unit,
    onSave: (clipId: String?, props: TextProperties, startMs: Long, durationMs: Long) -> Unit,
    onDelete: ((String) -> Unit)? = null
) {
    var props by remember(existingClip?.id) {
        mutableStateOf(existingClip?.textProperties ?: TextProperties())
    }
    var startSeconds by remember(existingClip?.id) {
        mutableFloatStateOf((existingClip?.startTimeMs ?: defaultStartMs) / 1000f)
    }
    var durationSeconds by remember(existingClip?.id) {
        mutableFloatStateOf((existingClip?.durationMs ?: 3000L) / 1000f)
    }

    val colorSwatches = listOf(
        0xFFFFFFFFL, 0xFF000000L, 0xFF00D2FFL, 0xFFFF9F1CL,
        0xFFFF4D6DL, 0xFF10B981L, 0xFFFACC15L, 0xFFA78BFAL
    )
    val bgSwatches = listOf(
        0x00000000L, 0xCC0B0D12L, 0xCCFFFFFFL, 0xCC00D2FFL, 0xCCFF9F1CL, 0xCCFF4D6DL
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                title = {
                    Text(
                        text = if (existingClip == null) "Add Text Layer" else "Edit Text Layer",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    if (existingClip != null && onDelete != null) {
                        IconButton(onClick = {
                            onDelete(existingClip.id)
                            onBack()
                        }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Text", tint = StudioCoral)
                        }
                    }
                    Button(
                        onClick = {
                            onSave(
                                existingClip?.id,
                                props,
                                (startSeconds * 1000f).toLong().coerceAtLeast(0L),
                                (durationSeconds * 1000f).toLong().coerceAtLeast(200L)
                            )
                            onBack()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StudioCyan, contentColor = StudioObsidian),
                        modifier = Modifier.padding(end = 8.dp).testTag("save_text_button")
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Apply")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .navigationBarsPadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Live Styled Preview Canvas
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .clip(MaterialTheme.shapes.medium)
                        .background(Color(0xFF06080C))
                        .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    val previewFont = when (props.font) {
                        EditorFont.SANS -> InterFontFamily
                        EditorFont.DISPLAY -> SpaceGroteskFontFamily
                        EditorFont.MONO -> JetBrainsMonoFontFamily
                        EditorFont.SERIF -> androidx.compose.ui.text.font.FontFamily.Serif
                        EditorFont.BOLD_CONDENSED -> androidx.compose.ui.text.font.FontFamily.SansSerif
                    }
                    Surface(
                        color = Color(props.backgroundColorArgb),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = props.text.ifBlank { "Preview Text" },
                            color = Color(props.textColorArgb),
                            fontFamily = previewFont,
                            fontSize = (props.fontSizeSp * 0.65f).coerceIn(14f, 44f).sp,
                            fontWeight = if (props.isBold) FontWeight.Bold else FontWeight.Normal,
                            fontStyle = if (props.isItalic) FontStyle.Italic else FontStyle.Normal,
                            textDecoration = if (props.isUnderline) TextDecoration.Underline else TextDecoration.None,
                            textAlign = when (props.alignment) {
                                TextAlignMode.LEFT -> TextAlign.Start
                                TextAlignMode.CENTER -> TextAlign.Center
                                TextAlignMode.RIGHT -> TextAlign.End
                            },
                            letterSpacing = props.letterSpacing.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = props.text,
                    onValueChange = { props = props.copy(text = it) },
                    label = { Text("Title / Caption Text") },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("text_editor_input")
                )

                // Font Selector
                Text("FONT FAMILY", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    EditorFont.entries.forEach { font ->
                        FilterChip(
                            selected = props.font == font,
                            onClick = { props = props.copy(font = font) },
                            label = { Text(font.label) }
                        )
                    }
                }

                // Formatting & Alignment Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { props = props.copy(isBold = !props.isBold) }) {
                            Icon(Icons.Default.FormatBold, contentDescription = "Bold", tint = if (props.isBold) StudioCyan else Color.Gray)
                        }
                        IconButton(onClick = { props = props.copy(isItalic = !props.isItalic) }) {
                            Icon(Icons.Default.FormatItalic, contentDescription = "Italic", tint = if (props.isItalic) StudioCyan else Color.Gray)
                        }
                        IconButton(onClick = { props = props.copy(isUnderline = !props.isUnderline) }) {
                            Icon(Icons.Default.FormatUnderlined, contentDescription = "Underline", tint = if (props.isUnderline) StudioCyan else Color.Gray)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { props = props.copy(alignment = TextAlignMode.LEFT) }) {
                            Icon(Icons.AutoMirrored.Filled.FormatAlignLeft, contentDescription = "Align Left", tint = if (props.alignment == TextAlignMode.LEFT) StudioAmber else Color.Gray)
                        }
                        IconButton(onClick = { props = props.copy(alignment = TextAlignMode.CENTER) }) {
                            Icon(Icons.Default.FormatAlignCenter, contentDescription = "Align Center", tint = if (props.alignment == TextAlignMode.CENTER) StudioAmber else Color.Gray)
                        }
                        IconButton(onClick = { props = props.copy(alignment = TextAlignMode.RIGHT) }) {
                            Icon(Icons.AutoMirrored.Filled.FormatAlignRight, contentDescription = "Align Right", tint = if (props.alignment == TextAlignMode.RIGHT) StudioAmber else Color.Gray)
                        }
                    }
                }

                Text("TEXT COLOR", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    colorSwatches.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(argb))
                                .border(
                                    width = if (props.textColorArgb == argb) 2.5.dp else 1.dp,
                                    color = if (props.textColorArgb == argb) StudioCyan else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { props = props.copy(textColorArgb = argb) }
                        )
                    }
                }

                Text("BACKGROUND PLATE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    bgSwatches.forEach { argb ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(if (argb == 0L) Color.DarkGray else Color(argb))
                                .border(
                                    width = if (props.backgroundColorArgb == argb) 2.5.dp else 1.dp,
                                    color = if (props.backgroundColorArgb == argb) StudioAmber else Color.Gray,
                                    shape = CircleShape
                                )
                                .clickable { props = props.copy(backgroundColorArgb = argb) }
                        )
                    }
                }

                Text("Font Size (${props.fontSizeSp.roundToInt()} sp)", style = MaterialTheme.typography.bodySmall)
                Slider(value = props.fontSizeSp, onValueChange = { props = props.copy(fontSizeSp = it) }, valueRange = 16f..96f)

                Text("Outline Width (${"%.1f".format(props.outlineWidthPx)} px)", style = MaterialTheme.typography.bodySmall)
                Slider(value = props.outlineWidthPx, onValueChange = { props = props.copy(outlineWidthPx = it) }, valueRange = 0f..10f)

                Text("Shadow Blur (${"%.1f".format(props.shadowRadiusPx)} px)", style = MaterialTheme.typography.bodySmall)
                Slider(value = props.shadowRadiusPx, onValueChange = { props = props.copy(shadowRadiusPx = it) }, valueRange = 0f..16f)

                Text("Letter Spacing (${"%.2f".format(props.letterSpacing)})", style = MaterialTheme.typography.bodySmall)
                Slider(value = props.letterSpacing, onValueChange = { props = props.copy(letterSpacing = it) }, valueRange = -0.05f..0.4f)

                Text("Line Spacing (${"%.2f".format(props.lineHeightMultiplier)}x)", style = MaterialTheme.typography.bodySmall)
                Slider(value = props.lineHeightMultiplier, onValueChange = { props = props.copy(lineHeightMultiplier = it) }, valueRange = 0.8f..2.2f)

                Text("INTRO ANIMATION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TextAnimation.NONE, TextAnimation.FADE_IN, TextAnimation.SLIDE_IN, TextAnimation.ZOOM_IN, TextAnimation.TYPEWRITER, TextAnimation.POP_UP).forEach { anim ->
                        FilterChip(
                            selected = props.animationIn == anim,
                            onClick = { props = props.copy(animationIn = anim) },
                            label = { Text(anim.label) }
                        )
                    }
                }

                Text("OUTRO ANIMATION", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(TextAnimation.NONE, TextAnimation.FADE_OUT, TextAnimation.SLIDE_OUT, TextAnimation.ZOOM_OUT).forEach { anim ->
                        FilterChip(
                            selected = props.animationOut == anim,
                            onClick = { props = props.copy(animationOut = anim) },
                            label = { Text(anim.label) }
                        )
                    }
                }

                Text("Animation Duration (${props.animationDurationMs} ms)", style = MaterialTheme.typography.bodySmall)
                Slider(
                    value = props.animationDurationMs.toFloat(),
                    onValueChange = { props = props.copy(animationDurationMs = it.toLong()) },
                    valueRange = 150f..2000f
                )

                Text("TIMING ON TIMELINE", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("Start Time (${"%.1f".format(startSeconds)}s)", style = MaterialTheme.typography.bodySmall)
                Slider(value = startSeconds, onValueChange = { startSeconds = it }, valueRange = 0f..120f)
                Text("Duration (${"%.1f".format(durationSeconds)}s)", style = MaterialTheme.typography.bodySmall)
                Slider(value = durationSeconds, onValueChange = { durationSeconds = it }, valueRange = 0.5f..60f)
            }
        }
    }
}
