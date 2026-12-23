package com.example.feature.reports

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.example.core.design.*
import com.example.core.export.PdfPageFormat
import com.example.core.export.PdfReportEngine
import com.example.ui.MainUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Spatial Glassmorphism PDF Preview screen (Screen 15 of showcase).
 * Renders the real generated PDF bytes onto a crisp paper-white preview sheet via PdfRenderer.
 */
@Composable
fun PdfPreviewScreen(
    state: MainUiState,
    previewType: String, // "SALARY" or "TIMESHEET"
    onBuildSalaryPdf: (PdfPageFormat) -> ByteArray,
    onBuildTimesheetPdf: (PdfPageFormat) -> ByteArray,
    onBack: () -> Unit,
    onNotify: (String, Boolean) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val clay = LocalClayColors.current
    val isFa = state.settings.languageCode == "fa"
    val p = state.settings.usePersianDigits
    val isSalary = previewType == "SALARY"
    var pdfFormat by remember { mutableStateOf(PdfPageFormat.A4_PORTRAIT) }
    var pdfBytes by remember { mutableStateOf<ByteArray?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pageIndex by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }
    var renderError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(previewType, pdfFormat, state.selectedJalaliYear, state.selectedJalaliMonth, state.latestPayrollResult) {
        pageIndex = 0
    }

    LaunchedEffect(previewType, pdfFormat, pageIndex, state.selectedJalaliYear, state.selectedJalaliMonth, state.latestPayrollResult) {
        renderError = null
        val result = withContext(Dispatchers.IO) {
            runCatching {
                val bytes = if (isSalary) onBuildSalaryPdf(pdfFormat) else onBuildTimesheetPdf(pdfFormat)
                val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val file = File(cacheDir, "preview_${previewType.lowercase()}_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.pdf")
                file.writeBytes(bytes)
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        val total = renderer.pageCount.coerceAtLeast(1)
                        val safeIdx = pageIndex.coerceIn(0, total - 1)
                        renderer.openPage(safeIdx).use { page ->
                            val scale = 2
                            val bmp = Bitmap.createBitmap(page.width * scale, page.height * scale, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            Triple(bytes, bmp, total to safeIdx)
                        }
                    }
                }
            }
        }
        result.onSuccess { (bytes, bmp, pageMeta) ->
            pdfBytes = bytes
            previewBitmap = bmp
            pageCount = pageMeta.first
            pageIndex = pageMeta.second
        }.onFailure {
            renderError = it.message
        }
    }

    val pdfSaver = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null && pdfBytes != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(pdfBytes) }
                    ?: error("Output stream unavailable")
            }.onSuccess {
                onNotify(if (isFa) "فایل PDF با موفقیت ذخیره شد." else "PDF saved successfully.", false)
            }.onFailure {
                onNotify(it.message ?: if (isFa) "خطا در ذخیره PDF" else "PDF save failed", true)
            }
        }
    }

    val sharePdf: () -> Unit = {
        val bytes = pdfBytes
        if (bytes != null) {
            runCatching {
                val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val fileName = "${previewType.lowercase()}_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.pdf"
                val file = File(cacheDir, fileName)
                file.writeBytes(bytes)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(intent, if (isFa) "اشتراک‌گذاری PDF" else "Share PDF"))
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SpatialSectionHeader(
            title = if (isFa) "پیش‌نمایش PDF" else "PDF Preview",
            subtitle = if (isSalary) {
                if (isFa) "فیش حقوقی — قابل چاپ و اشتراک‌گذاری" else "Salary Slip — Ready to Print"
            } else {
                if (isFa) "تایم‌شیت ماهانه" else "Monthly Timesheet"
            },
            onBack = onBack
        )

        ClayTabBar(
            tabs = listOf("A4", "A5"),
            selectedIndex = if (pdfFormat == PdfPageFormat.A4_PORTRAIT) 0 else 1,
            onTabSelected = { idx ->
                pdfFormat = if (idx == 0) PdfPageFormat.A4_PORTRAIT else PdfPageFormat.A5_PORTRAIT
            }
        )

        // Framed bright paper-white preview sheet inside dark spatial glass canvas
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .clip(RoundedCornerShape(22.dp))
                .background(clay.surface.copy(alpha = 0.55f))
                .border(1.dp, clay.glassBorder, RoundedCornerShape(22.dp))
                .padding(12.dp),
            contentAlignment = Alignment.Center
        ) {
            when {
                previewBitmap != null -> {
                    Image(
                        bitmap = previewBitmap!!.asImageBitmap(),
                        contentDescription = if (isFa) "پیش‌نمایش فایل PDF" else "PDF Preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(12.dp, RoundedCornerShape(10.dp))
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White)
                    )
                }
                renderError != null -> {
                    Text(renderError!!, color = clay.red, style = MaterialTheme.typography.bodyMedium)
                }
                else -> {
                    CircularProgressIndicator(color = clay.cyan)
                }
            }
        }

        // Multi-page pagination controls when PDF has more than 1 page
        if (pageCount > 1) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                ClayIconButton(
                    icon = Icons.Rounded.ChevronRight,
                    contentDescription = if (isFa) "صفحه قبل" else "Prev Page",
                    onClick = { if (pageIndex > 0) pageIndex-- },
                    tint = if (pageIndex > 0) clay.cyan else clay.textSecondary
                )
                Spacer(Modifier.width(8.dp))
                ClayStatusBadge(
                    label = if (isFa) {
                        "صفحه ${com.example.core.common.Formatters.formatNumber((pageIndex + 1).toLong(), p)} از ${com.example.core.common.Formatters.formatNumber(pageCount.toLong(), p)}"
                    } else {
                        "Page ${pageIndex + 1} / $pageCount"
                    },
                    color = clay.cyan
                )
                Spacer(Modifier.width(8.dp))
                ClayIconButton(
                    icon = Icons.Rounded.ChevronLeft,
                    contentDescription = if (isFa) "صفحه بعد" else "Next Page",
                    onClick = { if (pageIndex < pageCount - 1) pageIndex++ },
                    tint = if (pageIndex < pageCount - 1) clay.cyan else clay.textSecondary
                )
            }
        }

        // Bottom dual action buttons matching Screen 15
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            ClayButton(
                text = if (isFa) "اشتراک‌گذاری PDF" else "Share PDF",
                icon = Icons.Rounded.Share,
                containerColor = clay.primary,
                outlined = true,
                enabled = pdfBytes != null,
                onClick = sharePdf,
                modifier = Modifier.weight(1f)
            )
            ClayButton(
                text = if (isFa) "چاپ / ${if (pdfFormat == PdfPageFormat.A4_PORTRAIT) "A4" else "A5"}" else "Print / Save",
                icon = Icons.Rounded.Print,
                containerColor = clay.primary,
                enabled = pdfBytes != null,
                onClick = {
                    val bytes = pdfBytes ?: return@ClayButton
                    PdfReportEngine.printPdfBytes(
                        context,
                        "${previewType}_${state.selectedJalaliYear}_${state.selectedJalaliMonth}",
                        bytes
                    )
                },
                modifier = Modifier.weight(1f)
            )
        }
        ClayButton(
            text = if (isFa) "ذخیره فایل در حافظه" else "Save PDF to Storage",
            icon = Icons.Rounded.Download,
            containerColor = clay.teal,
            enabled = pdfBytes != null,
            onClick = {
                pdfSaver.launch("${previewType.lowercase()}_${state.selectedJalaliYear}_${state.selectedJalaliMonth}.pdf")
            },
            modifier = Modifier.fillMaxWidth()
        )
    }
}
