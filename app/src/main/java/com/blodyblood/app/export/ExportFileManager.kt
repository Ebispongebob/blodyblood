package com.blodyblood.app.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class GeneratedExportArtifact(
    val generationId: Long,
    val snapshot: ExportReportSnapshot,
    val file: File,
)

@Singleton
class ExportFileManager @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private val exportRootDir: File
        get() = File(context.cacheDir, EXPORT_SUBDIR).apply { mkdirs() }

    suspend fun generateReportFile(
        snapshot: ExportReportSnapshot,
        generationId: Long,
        activeFile: File?,
    ): GeneratedExportArtifact = withContext(Dispatchers.IO) {
        cleanupStaleCaches(activeFile = activeFile)
        val runDir = File(exportRootDir, UUID.randomUUID().toString()).apply { mkdirs() }
        val targetFile = File(runDir, snapshot.fileName)
        try {
            when (snapshot.format) {
                ExportFormat.PDF -> PdfReportGenerator.generate(snapshot, targetFile)
                ExportFormat.EXCEL -> XlsxReportGenerator.generate(snapshot, targetFile)
            }
            if (!targetFile.exists() || targetFile.length() <= 0L) {
                throw IOException("导出文件为空")
            }
            GeneratedExportArtifact(
                generationId = generationId,
                snapshot = snapshot,
                file = targetFile,
            )
        } catch (t: Throwable) {
            runDir.deleteRecursively()
            throw t
        }
    }

    fun cleanupStaleCaches(activeFile: File?) {
        val root = File(context.cacheDir, EXPORT_SUBDIR)
        if (!root.exists()) return
        val cutoff = System.currentTimeMillis() - STALE_TTL_MILLIS
        val activeParent = activeFile?.parentFile?.canonicalPath
        root.listFiles()?.forEach { child ->
            val childPath = runCatching { child.canonicalPath }.getOrNull()
            if (childPath != null && childPath == activeParent) return@forEach
            if (child.lastModified() < cutoff) {
                child.deleteRecursively()
            }
        }
    }

    fun buildShareChooserIntent(artifact: GeneratedExportArtifact): Intent {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, artifact.file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = artifact.snapshot.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, artifact.snapshot.fileName)
            putExtra(Intent.EXTRA_TITLE, artifact.snapshot.fileName)
            clipData = ClipData.newUri(context.contentResolver, artifact.snapshot.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        return Intent.createChooser(sendIntent, "分享复诊报告").apply {
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun writeArtifactToUri(artifact: GeneratedExportArtifact, targetUri: Uri) =
        withContext(Dispatchers.IO) {
            if (!artifact.file.exists()) {
                throw IOException("报告文件已失效，请重新生成")
            }
            val outputStream = context.contentResolver.openOutputStream(targetUri, "wt")
                ?: throw IOException("无法写入目标文件")
            outputStream.use { out ->
                FileInputStream(artifact.file).use { input ->
                    input.copyTo(out)
                }
                out.flush()
            }
        }

    fun startPdfPrint(activityContext: Context, artifact: GeneratedExportArtifact) {
        require(artifact.snapshot.format == ExportFormat.PDF) { "仅支持打印 PDF 报告" }
        val printManager = activityContext.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: throw IllegalStateException("当前设备不支持打印服务")
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
            .build()
        val adapter = PdfFilePrintDocumentAdapter(
            context = activityContext,
            pdfFile = artifact.file,
            documentName = artifact.snapshot.fileName,
        )
        printManager.print(artifact.snapshot.fileName, adapter, attributes)
    }

    private companion object {
        const val EXPORT_SUBDIR = "export_reports"
        const val STALE_TTL_MILLIS = 24L * 60L * 60L * 1000L
    }
}
