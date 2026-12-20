package com.loveconnect.app.feature.chat

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.loveconnect.app.data.LoveRepository
import com.loveconnect.core.common.storage.VaultStorageCalculator
import com.loveconnect.core.database.entity.VaultItemEntity
import com.loveconnect.core.designsystem.components.LoveButton
import com.loveconnect.core.designsystem.components.LoveButtonVariant
import com.loveconnect.core.designsystem.components.LoveIcon
import com.loveconnect.core.designsystem.icons.LoveIcons
import com.loveconnect.core.designsystem.theme.LoveTheme
import com.loveconnect.core.designsystem.tokens.LoveRadius
import com.loveconnect.core.designsystem.tokens.LoveSpacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Full-screen in-app viewer for shared files (TXT/MD/JSON/CSV/Code, sandboxed HTML, native PDF,
 * Images, and external FileProvider fallback) with one-tap Download to Downloads/Love Connect.
 */
@Composable
fun ChatFileViewerDialog(
    fileName: String,
    vaultItem: VaultItemEntity,
    repository: LoveRepository,
    onDismiss: () -> Unit,
) {
    val colors = LoveTheme.colors
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var isLoading by remember(vaultItem.id) { mutableStateOf(true) }
    var errorMsg by remember(vaultItem.id) { mutableStateOf<String?>(null) }
    var plainBytes by remember(vaultItem.id) { mutableStateOf<ByteArray?>(null) }
    var pdfPages by remember(vaultItem.id) { mutableStateOf<List<Bitmap>>(emptyList()) }

    val lowerName = fileName.lowercase()
    val mime = vaultItem.mimeType.lowercase()
    val isPdf = lowerName.endsWith(".pdf") || mime.contains("pdf")
    val isHtml = lowerName.endsWith(".html") || lowerName.endsWith(".htm") || mime.contains("html")
    val isImage = mime.startsWith("image/")
    val isText = !isHtml && !isPdf && !isImage && (
        mime.startsWith("text/") ||
            mime.contains("json") ||
            mime.contains("xml") ||
            listOf(".txt", ".md", ".csv", ".log", ".json", ".xml", ".kt", ".java", ".py", ".js", ".ts", ".css", ".yaml", ".yml", ".ini", ".cfg")
                .any { lowerName.endsWith(it) }
        )

    LaunchedEffect(vaultItem.id) {
        isLoading = true
        errorMsg = null
        runCatching {
            val ready = repository.ensureVaultItemDownloaded(vaultItem)
            val bytes = repository.decryptVaultImageToRam(ready)
            plainBytes = bytes
            if (isPdf) {
                pdfPages = withContext(Dispatchers.IO) {
                    val tmpPdf = File(context.cacheDir, "shared_view/view_${vaultItem.id}.pdf").apply {
                        parentFile?.mkdirs()
                        writeBytes(bytes)
                    }
                    val rendered = mutableListOf<Bitmap>()
                    ParcelFileDescriptor.open(tmpPdf, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val count = minOf(renderer.pageCount, 20)
                            for (i in 0 until count) {
                                renderer.openPage(i).use { page ->
                                    val w = 1080
                                    val h = (w * page.height / page.width.coerceAtLeast(1)).coerceIn(200, 2200)
                                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                    bmp.eraseColor(android.graphics.Color.WHITE)
                                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                                    rendered += bmp
                                }
                            }
                        }
                    }
                    rendered
                }
            }
        }.onFailure { err ->
            errorMsg = err.message ?: "Could not open file"
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.canvas)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Header
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.surfacePrimary)
                    .border(1.dp, colors.borderPrimary)
                    .padding(horizontal = LoveSpacing.Space100, vertical = LoveSpacing.Space100),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(LoveRadius.R12))
                            .background(colors.surfaceSecondary)
                            .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12))
                            .clickable { onDismiss() },
                    ) {
                        LoveIcon(iconRes = LoveIcons.ArrowLeft, contentDescription = "Close viewer", size = 18.dp)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = fileName,
                            style = LoveTheme.type.title4,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = VaultStorageCalculator.formatBytes(vaultItem.sizeBytes),
                            style = LoveTheme.type.monoCaption,
                            color = colors.textSecondary,
                        )
                    }
                }
                Spacer(modifier = Modifier.width(8.dp))
                LoveButton(
                    text = "Save",
                    leadingIcon = LoveIcons.Download,
                    variant = LoveButtonVariant.Primary,
                    onClick = {
                        scope.launch {
                            repository.exportVaultFileToDownloads(vaultItem, fileName)
                                .onSuccess { savedName -> repository.showTopToast("Saved to Downloads/Love Connect/$savedName") }
                                .onFailure { repository.showTopToast("Could not download file", isError = true) }
                        }
                    },
                )
            }

            // Content Body
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(LoveSpacing.Space100),
            ) {
                when {
                    isLoading -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = colors.actionPrimary, strokeWidth = 3.dp)
                        Spacer(modifier = Modifier.height(10.dp))
                        Text("Opening $fileName...", style = LoveTheme.type.caption3, color = colors.textSecondary)
                    }
                    errorMsg != null -> Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        LoveIcon(LoveIcons.File, contentDescription = null, tint = colors.error, size = 36.dp)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(errorMsg!!, style = LoveTheme.type.body4, color = colors.textSecondary)
                    }
                    isPdf && pdfPages.isNotEmpty() -> {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState()),
                        ) {
                            pdfPages.forEachIndexed { idx, bmp ->
                                Image(
                                    bitmap = bmp.asImageBitmap(),
                                    contentDescription = "Page ${idx + 1}",
                                    contentScale = ContentScale.FillWidth,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(LoveRadius.R12))
                                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R12)),
                                )
                            }
                        }
                    }
                    isHtml && plainBytes != null -> {
                        val htmlText = remember(plainBytes) { String(plainBytes!!, Charsets.UTF_8) }
                        AndroidView(
                            factory = { ctx ->
                                WebView(ctx).apply {
                                    settings.javaScriptEnabled = false
                                    settings.allowFileAccess = false
                                    settings.allowContentAccess = false
                                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                                    loadDataWithBaseURL(null, htmlText, "text/html", "UTF-8", null)
                                }
                            },
                            modifier = Modifier
                                .fillMaxSize()
                                .clip(RoundedCornerShape(LoveRadius.R16))
                                .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16)),
                        )
                    }
                    isText && plainBytes != null -> {
                        val txt = remember(plainBytes) { String(plainBytes!!, Charsets.UTF_8).take(180_000) }
                        Column(modifier = Modifier.fillMaxSize()) {
                            Row(
                                horizontalArrangement = Arrangement.End,
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                            ) {
                                LoveButton(
                                    text = "Copy text",
                                    leadingIcon = LoveIcons.Copy,
                                    variant = LoveButtonVariant.Secondary,
                                    onClick = {
                                        clipboard.setText(AnnotatedString(txt))
                                        repository.showTopToast("Copied file text")
                                    },
                                )
                            }
                            SelectionContainer {
                                Box(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .clip(RoundedCornerShape(LoveRadius.R16))
                                        .background(colors.surfacePrimary)
                                        .border(1.dp, colors.borderPrimary, RoundedCornerShape(LoveRadius.R16))
                                        .verticalScroll(rememberScrollState())
                                        .horizontalScroll(rememberScrollState())
                                        .padding(14.dp),
                                ) {
                                    Text(
                                        text = txt,
                                        color = colors.textPrimary,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp,
                                    )
                                }
                            }
                        }
                    }
                    isImage && plainBytes != null -> {
                        val bmp = remember(plainBytes) {
                            android.graphics.BitmapFactory.decodeByteArray(plainBytes!!, 0, plainBytes!!.size)
                        }
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = fileName,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(LoveRadius.R16)),
                            )
                        }
                    }
                    else -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.padding(24.dp),
                        ) {
                            LoveIcon(LoveIcons.File, contentDescription = null, tint = colors.textAccent, size = 44.dp)
                            Text(fileName, style = LoveTheme.type.title3, color = colors.textPrimary)
                            Text(
                                "Open this file with another app or save it to Downloads.",
                                style = LoveTheme.type.body5,
                                color = colors.textSecondary,
                            )
                            LoveButton(
                                text = "Open with app",
                                leadingIcon = LoveIcons.Share,
                                onClick = {
                                    val bytes = plainBytes ?: return@LoveButton
                                    scope.launch {
                                        runCatching {
                                            val safe = fileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
                                            val shared = withContext(Dispatchers.IO) {
                                                File(context.cacheDir, "shared_view/$safe").apply {
                                                    parentFile?.mkdirs()
                                                    writeBytes(bytes)
                                                }
                                            }
                                            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shared)
                                            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(uri, vaultItem.mimeType.ifBlank { "*/*" })
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            context.startActivity(Intent.createChooser(viewIntent, "Open $fileName"))
                                        }.onFailure {
                                            repository.showTopToast("No app found to open this file", isError = true)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }
}
