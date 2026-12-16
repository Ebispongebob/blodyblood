package com.blodyblood.app.ui.export

import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.blodyblood.app.ui.theme.BlodySpacing
import com.blodyblood.app.ui.trends.TrendsPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import androidx.compose.ui.graphics.Color as ComposeColor

@Composable
fun PdfFilePreviewSection(
    pdfFile: File,
    generationId: Long,
    palette: TrendsPalette,
    modifier: Modifier = Modifier,
) {
    var pageCount by remember(generationId) { mutableIntStateOf(0) }
    var currentPage by remember(generationId) { mutableIntStateOf(0) }
    var zoomed by remember(generationId) { mutableStateOf(false) }
    var renderedBitmap by remember(generationId) { mutableStateOf<Bitmap?>(null) }
    var renderError by remember(generationId) { mutableStateOf<String?>(null) }
    var rendering by remember(generationId) { mutableStateOf(true) }

    val density = LocalDensity.current

    DisposableEffect(generationId) {
        onDispose {
            renderedBitmap?.recycle()
            renderedBitmap = null
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val containerWidthDp = maxWidth
            val targetWidthDp = if (zoomed) (containerWidthDp * 1.65f).coerceAtLeast(560.dp) else containerWidthDp
            val renderPixelWidth = with(density) { targetWidthDp.roundToPx().coerceIn(540, 1600) }

            LaunchedEffect(generationId, pdfFile.absolutePath, currentPage, renderPixelWidth) {
                rendering = true
                renderError = null
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                val total = renderer.pageCount
                                val safePage = currentPage.coerceIn(0, (total - 1).coerceAtLeast(0))
                                val bmp = if (total > 0) {
                                    renderer.openPage(safePage).use { page ->
                                        val aspect = page.height.toFloat() / page.width.toFloat().coerceAtLeast(1f)
                                        val bmpW = renderPixelWidth
                                        val bmpH = (bmpW * aspect).toInt().coerceAtLeast(1)
                                        Bitmap.createBitmap(bmpW, bmpH, Bitmap.Config.ARGB_8888).also { bitmap ->
                                            bitmap.eraseColor(Color.WHITE)
                                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                        }
                                    }
                                } else {
                                    null
                                }
                                Triple(total, safePage, bmp)
                            }
                        }
                    }
                }
                result.onSuccess { (total, safePage, newBmp) ->
                    val oldBmp = renderedBitmap
                    pageCount = total
                    currentPage = safePage
                    renderedBitmap = newBmp
                    oldBmp?.recycle()
                    rendering = false
                }.onFailure {
                    renderError = "无法预览 PDF 页面"
                    rendering = false
                }
            }

            val hScroll = rememberScrollState()
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (zoomed) Modifier.horizontalScroll(hScroll) else Modifier),
                contentAlignment = Alignment.TopCenter,
            ) {
                Box(
                    modifier = Modifier
                        .then(if (zoomed) Modifier.width(targetWidthDp) else Modifier.fillMaxWidth())
                        .aspectRatio(595f / 842f)
                        .shadow(elevation = 2.dp, shape = RoundedCornerShape(6.dp))
                        .clip(RoundedCornerShape(6.dp))
                        .background(ComposeColor.White)
                        .border(0.5.dp, palette.line, RoundedCornerShape(6.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    val bmp = renderedBitmap
                    when {
                        renderError != null -> {
                            Text(
                                text = renderError ?: "",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                        bmp != null -> {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "复诊报告第 ${currentPage + 1} 页预览",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        rendering -> {
                            CircularProgressIndicator(
                                color = palette.teal,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                    }
                }
            }
        }

        val total = pageCount.coerceAtLeast(1)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            IconButton(
                onClick = { if (currentPage > 0) currentPage -= 1 },
                enabled = currentPage > 0 && !rendering,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowLeft,
                    contentDescription = "上一页",
                    tint = if (currentPage > 0) palette.ink else palette.secondary.copy(alpha = 0.4f),
                )
            }

            TextButton(
                onClick = { zoomed = !zoomed },
                modifier = Modifier.defaultMinSize(minHeight = BlodySpacing.MinTouchTarget),
            ) {
                Text(
                    text = "${currentPage + 1} / $total  ·  ${if (zoomed) "适合宽度" else "放大"}",
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = palette.teal,
                )
            }

            IconButton(
                onClick = { if (currentPage < total - 1) currentPage += 1 },
                enabled = currentPage < total - 1 && !rendering,
                modifier = Modifier.size(BlodySpacing.MinTouchTarget),
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = "下一页",
                    tint = if (currentPage < total - 1) palette.ink else palette.secondary.copy(alpha = 0.4f),
                )
            }
        }
    }
}
