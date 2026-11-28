package com.example.ui.components

import android.graphics.BitmapFactory
import android.graphics.Typeface
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.SubscriptSpan
import android.text.style.SuperscriptSpan
import android.text.style.UnderlineSpan
import android.util.Base64
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BrokenImage
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.BaselineShift
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.core.text.HtmlCompat
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest

sealed interface RichSegment {
    data class TextSegment(val rawText: String) : RichSegment
    data class ImageSegment(val source: String) : RichSegment
}

object RichContentParser {

    private val imgOrMarkdownRegex = Regex(
        """<img\b[^>]*\bsrc\s*=\s*["']([^"']+)["'][^>]*>|!\[[^]]*]\(([^)]+)\)""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val standaloneImageUrlRegex = Regex(
        """(?m)^\s*(https?://\S+\.(?:png|jpe?g|webp|gif)(?:\?\S*)?)\s*$""",
        setOf(RegexOption.IGNORE_CASE)
    )

    private val htmlTagOrEntityRegex = Regex("""</?[a-zA-Z][^>]*>|&(?:[a-zA-Z]+|#\d+|#x[0-9a-fA-F]+);""")

    fun parseSegments(rawText: String, explicitImageUrl: String? = null): List<RichSegment> {
        val segments = mutableListOf<RichSegment>()

        val normalizedInput = standaloneImageUrlRegex.replace(rawText) { match ->
            "\n<img src=\"${match.groupValues[1].trim()}\">\n"
        }

        var cursor = 0
        for (match in imgOrMarkdownRegex.findAll(normalizedInput)) {
            if (match.range.first > cursor) {
                val chunk = normalizedInput.substring(cursor, match.range.first)
                if (chunk.isNotBlank()) {
                    segments.add(RichSegment.TextSegment(chunk.trim()))
                }
            }
            val src = match.groupValues[1].ifBlank { match.groupValues[2] }.trim()
            if (src.isNotBlank()) {
                segments.add(RichSegment.ImageSegment(src))
            }
            cursor = match.range.last + 1
        }

        if (cursor < normalizedInput.length) {
            val tail = normalizedInput.substring(cursor)
            if (tail.isNotBlank()) {
                segments.add(RichSegment.TextSegment(tail.trim()))
            }
        }

        val explicit = explicitImageUrl?.trim()
        if (!explicit.isNullOrBlank()) {
            val alreadyIncluded = segments.any {
                it is RichSegment.ImageSegment && it.source == explicit
            }
            if (!alreadyIncluded) {
                segments.add(0, RichSegment.ImageSegment(explicit))
            }
        }

        return segments
    }

    fun containsHtml(text: String): Boolean = htmlTagOrEntityRegex.containsMatchIn(text)

    fun toAnnotatedString(rawText: String): AnnotatedString {
        if (!containsHtml(rawText)) {
            return AnnotatedString(rawText)
        }
        val prepared = rawText
            .replace("\r\n", "\n")
            .let { src ->
                // Preserve plain newlines inside partial HTML if <br>/<p> aren't wrapping everything
                if (!src.contains("<br", ignoreCase = true) && !src.contains("<p", ignoreCase = true)) {
                    src.replace("\n", "<br>")
                } else {
                    src
                }
            }
        val spanned = HtmlCompat.fromHtml(prepared, HtmlCompat.FROM_HTML_MODE_LEGACY)
        return spannedToAnnotatedString(spanned)
    }

    fun spannedToAnnotatedString(spanned: Spanned): AnnotatedString {
        val raw = spanned.toString().trimEnd('\n', ' ')
        if (raw.isEmpty()) return AnnotatedString("")
        val maxLen = raw.length

        return buildAnnotatedString {
            append(raw)
            val spans = spanned.getSpans(0, spanned.length, Any::class.java)
            for (span in spans) {
                val start = spanned.getSpanStart(span).coerceIn(0, maxLen)
                val end = spanned.getSpanEnd(span).coerceIn(0, maxLen)
                if (start >= end) continue

                when (span) {
                    is StyleSpan -> when (span.style) {
                        Typeface.BOLD -> addStyle(SpanStyle(fontWeight = FontWeight.Bold), start, end)
                        Typeface.ITALIC -> addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, end)
                        Typeface.BOLD_ITALIC -> addStyle(
                            SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Italic),
                            start,
                            end
                        )
                    }
                    is UnderlineSpan -> addStyle(
                        SpanStyle(textDecoration = TextDecoration.Underline),
                        start,
                        end
                    )
                    is StrikethroughSpan -> addStyle(
                        SpanStyle(textDecoration = TextDecoration.LineThrough),
                        start,
                        end
                    )
                    is SuperscriptSpan -> addStyle(
                        SpanStyle(
                            baselineShift = BaselineShift.Superscript,
                            fontSize = 0.75.em
                        ),
                        start,
                        end
                    )
                    is SubscriptSpan -> addStyle(
                        SpanStyle(
                            baselineShift = BaselineShift.Subscript,
                            fontSize = 0.75.em
                        ),
                        start,
                        end
                    )
                    is RelativeSizeSpan -> addStyle(
                        SpanStyle(fontSize = span.sizeChange.em),
                        start,
                        end
                    )
                    is ForegroundColorSpan -> addStyle(
                        SpanStyle(color = Color(span.foregroundColor)),
                        start,
                        end
                    )
                }
            }
        }
    }
}

@Composable
fun RichExamContent(
    rawText: String,
    explicitImageUrl: String? = null,
    textStyle: TextStyle,
    textColor: Color,
    onImageClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    maxImageHeightDp: Int = 240
) {
    val segments = remember(rawText, explicitImageUrl) {
        RichContentParser.parseSegments(rawText, explicitImageUrl)
    }

    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        segments.forEach { segment ->
            when (segment) {
                is RichSegment.TextSegment -> {
                    val annotated = remember(segment.rawText) {
                        RichContentParser.toAnnotatedString(segment.rawText)
                    }
                    if (annotated.text.isNotBlank()) {
                        Text(
                            text = annotated,
                            style = textStyle,
                            color = textColor
                        )
                    }
                }
                is RichSegment.ImageSegment -> {
                    ExamInlineImage(
                        source = segment.source,
                        maxHeightDp = maxImageHeightDp,
                        onClick = { onImageClick(segment.source) }
                    )
                }
            }
        }
    }
}

@Composable
fun ExamInlineImage(
    source: String,
    maxHeightDp: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    var retryKey by remember { mutableIntStateOf(0) }
    val base64Bitmap = remember(source) { decodeDataUriBitmap(source) }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .border(
                1.dp,
                MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
                RoundedCornerShape(12.dp)
            )
    ) {
        if (source.startsWith("data:image", ignoreCase = true)) {
            if (base64Bitmap != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onClick)
                        .testTag("exam_inline_image")
                ) {
                    Image(
                        bitmap = base64Bitmap,
                        contentDescription = "Gambar soal ujian",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 80.dp, max = maxHeightDp.dp)
                            .padding(6.dp)
                    )
                    ZoomHintBadge(modifier = Modifier.align(Alignment.BottomEnd))
                }
            } else {
                ImageLoadErrorBox(
                    message = "Format gambar tidak valid",
                    showRetry = false,
                    onRetry = {}
                )
            }
        } else {
            val context = LocalContext.current
            SubcomposeAsyncImage(
                model = ImageRequest.Builder(context)
                    .data(source)
                    .setParameter("retry_key", retryKey, memoryCacheKey = null)
                    .crossfade(true)
                    .build(),
                contentDescription = "Gambar soal ujian",
                contentScale = ContentScale.Fit,
                loading = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(26.dp), strokeWidth = 2.5.dp)
                    }
                },
                error = {
                    ImageLoadErrorBox(
                        message = "Gagal memuat gambar",
                        showRetry = true,
                        onRetry = { retryKey++ }
                    )
                },
                success = { state ->
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(onClick = onClick)
                            .testTag("exam_inline_image")
                    ) {
                        Image(
                            painter = state.painter,
                            contentDescription = "Gambar soal ujian",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 80.dp, max = maxHeightDp.dp)
                                .padding(6.dp)
                        )
                        ZoomHintBadge(modifier = Modifier.align(Alignment.BottomEnd))
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ZoomHintBadge(modifier: Modifier = Modifier) {
    Surface(
        color = Color(0x990F172A),
        shape = RoundedCornerShape(8.dp),
        modifier = modifier.padding(8.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.ZoomIn,
                contentDescription = "Perbesar gambar",
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = "Perbesar",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ImageLoadErrorBox(
    message: String,
    showRetry: Boolean,
    onRetry: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = Icons.Filled.BrokenImage,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(28.dp)
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (showRetry) {
            TextButton(onClick = onRetry) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text("Muat Ulang")
            }
        }
    }
}

@Composable
fun ZoomableImageOverlay(
    imageSource: String,
    onDismiss: () -> Unit
) {
    BackHandler(enabled = true) {
        onDismiss()
    }

    var scale by remember(imageSource) { mutableFloatStateOf(1f) }
    var offset by remember(imageSource) { mutableStateOf(Offset.Zero) }
    var retryKey by remember(imageSource) { mutableIntStateOf(0) }
    val base64Bitmap = remember(imageSource) { decodeDataUriBitmap(imageSource) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xEB020617))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {}
            )
            .testTag("image_zoom_overlay")
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(imageSource) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val newScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = newScale
                        offset = if (newScale > 1f) {
                            offset + pan
                        } else {
                            Offset.Zero
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            val imageModifier = Modifier
                .fillMaxSize()
                .padding(16.dp)
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )

            if (imageSource.startsWith("data:image", ignoreCase = true) && base64Bitmap != null) {
                Image(
                    bitmap = base64Bitmap,
                    contentDescription = "Pratinjau gambar diperbesar",
                    contentScale = ContentScale.Fit,
                    modifier = imageModifier
                )
            } else {
                val context = LocalContext.current
                SubcomposeAsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(imageSource)
                        .setParameter("retry_key", retryKey, memoryCacheKey = null)
                        .crossfade(true)
                        .build(),
                    contentDescription = "Pratinjau gambar diperbesar",
                    contentScale = ContentScale.Fit,
                    loading = {
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Color.White)
                        }
                    },
                    error = {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Filled.BrokenImage,
                                contentDescription = null,
                                tint = Color(0xFFCBD5E1),
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            Text(
                                text = "Gagal memuat pratinjau gambar",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFFE2E8F0)
                            )
                            Spacer(modifier = Modifier.size(8.dp))
                            TextButton(onClick = { retryKey++ }) {
                                Icon(
                                    imageVector = Icons.Filled.Refresh,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Muat Ulang", color = Color.White)
                            }
                        }
                    },
                    modifier = imageModifier
                )
            }
        }

        IconButton(
            onClick = onDismiss,
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = Color(0x990F172A),
                contentColor = Color.White
            ),
            modifier = Modifier
                .align(Alignment.TopEnd)
                .statusBarsPadding()
                .padding(top = 12.dp, end = 16.dp)
                .size(48.dp)
                .clip(CircleShape)
                .testTag("close_image_zoom_button")
        ) {
            Icon(
                imageVector = Icons.Filled.Close,
                contentDescription = "Tutup pratinjau gambar"
            )
        }

        Surface(
            color = Color(0x990F172A),
            shape = RoundedCornerShape(999.dp),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Cubit layar untuk memperbesar gambar",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp)
            )
        }
    }
}

private fun decodeDataUriBitmap(source: String): ImageBitmap? {
    if (!source.startsWith("data:image", ignoreCase = true)) return null
    val commaIndex = source.indexOf(',')
    if (commaIndex == -1 || commaIndex >= source.length - 1) return null
    return try {
        val base64Part = source.substring(commaIndex + 1).trim()
        val bytes = Base64.decode(base64Part, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
    } catch (_: Exception) {
        null
    }
}
