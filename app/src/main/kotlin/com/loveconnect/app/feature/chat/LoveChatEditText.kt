package com.loveconnect.app.feature.chat

import android.content.ClipData
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.widget.EditText
import androidx.core.view.ContentInfoCompat
import androidx.core.view.ViewCompat
import androidx.core.view.inputmethod.EditorInfoCompat
import androidx.core.view.inputmethod.InputConnectionCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream

private const val MAX_CHAT_KEYBOARD_MEDIA_BYTES = 12 * 1024 * 1024

/**
 * Native AppCompatEditText wrapper that guarantees Gboard / Samsung / HiOS / SwiftKey
 * keyboard GIF & sticker pickers remain enabled and deliver animated GIF/WebP bytes cleanly.
 */
class LoveChatEditText(context: Context) : EditText(context) {

    var onTextChangedCallback: ((String) -> Unit)? = null
    var onReceiveKeyboardMedia: ((bytes: ByteArray, mimeType: String) -> Unit)? = null
    var mediaScope: CoroutineScope? = null

    private var suppressWatcher = false

    init {
        background = null
        setPadding(0, 4, 0, 4)
        gravity = Gravity.CENTER_VERTICAL or Gravity.START
        inputType = InputType.TYPE_CLASS_TEXT or
            InputType.TYPE_TEXT_FLAG_MULTI_LINE or
            InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
        maxLines = 4
        imeOptions = EditorInfo.IME_FLAG_NO_EXTRACT_UI
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f)
        setTextColor(Color.WHITE)
        setHintTextColor(Color.argb(145, 255, 255, 255))

        addTextChangedListener(
            object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) {
                    if (!suppressWatcher) {
                        onTextChangedCallback?.invoke(s?.toString().orEmpty())
                    }
                }
            },
        )

        val mimeTypes = arrayOf("image/gif", "image/webp", "image/png", "image/jpeg", "image/*")
        ViewCompat.setOnReceiveContentListener(this, mimeTypes) { _, payload ->
            val clip: ClipData = payload.clip
            var handled = false
            for (i in 0 until clip.itemCount) {
                val uri = clip.getItemAt(i).uri ?: continue
                handled = true
                deliverUriBytes(uri)
            }
            if (handled) null else payload
        }
    }

    fun setTextSafely(newText: String) {
        val current = text?.toString().orEmpty()
        if (current == newText) return
        suppressWatcher = true
        setText(newText)
        setSelection(newText.length)
        suppressWatcher = false
    }

    override fun onCreateInputConnection(outAttrs: EditorInfo): InputConnection? {
        val ic = super.onCreateInputConnection(outAttrs) ?: return null
        val mimes = arrayOf("image/gif", "image/webp", "image/png", "image/jpeg", "image/*")
        EditorInfoCompat.setContentMimeTypes(outAttrs, mimes)
        val callback = InputConnectionCompat.OnCommitContentListener { inputContentInfo, flags, _ ->
            if ((flags and InputConnectionCompat.INPUT_CONTENT_GRANT_READ_URI_PERMISSION) != 0) {
                runCatching { inputContentInfo.requestPermission() }.onFailure { return@OnCommitContentListener false }
            }
            val uri = inputContentInfo.contentUri
            deliverUriBytes(uri, inputContentInfo.description.let { if (it.mimeTypeCount > 0) it.getMimeType(0) else null }) {
                runCatching { inputContentInfo.releasePermission() }
            }
            true
        }
        return InputConnectionCompat.createWrapper(ic, outAttrs, callback)
    }

    private fun deliverUriBytes(uri: Uri, hintMime: String? = null, onFinally: (() -> Unit)? = null) {
        val scope = mediaScope ?: CoroutineScope(Dispatchers.Main)
        val appCtx = context.applicationContext
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                try {
                    val bytes = appCtx.contentResolver.openInputStream(uri)?.use { readCapped(it) }
                    if (bytes == null || bytes.isEmpty()) return@withContext null
                    val resolvedMime = resolveMime(appCtx.contentResolver.getType(uri), hintMime, bytes)
                    bytes to resolvedMime
                } catch (_: Throwable) {
                    null
                } finally {
                    onFinally?.invoke()
                }
            }
            if (result != null) {
                onReceiveKeyboardMedia?.invoke(result.first, result.second)
            }
        }
    }

    private fun readCapped(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(16 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_CHAT_KEYBOARD_MEDIA_BYTES) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun resolveMime(resolverMime: String?, hintMime: String?, bytes: ByteArray): String {
        if (bytes.size >= 6) {
            val header = String(bytes, 0, 6, Charsets.US_ASCII)
            if (header == "GIF87a" || header == "GIF89a") return "image/gif"
        }
        if (bytes.size >= 12) {
            val riff = String(bytes, 0, 4, Charsets.US_ASCII)
            val webp = String(bytes, 8, 4, Charsets.US_ASCII)
            if (riff == "RIFF" && webp == "WEBP") return "image/webp"
        }
        val candidate = resolverMime ?: hintMime
        return if (!candidate.isNullOrBlank() && candidate != "image/*") candidate else "image/jpeg"
    }
}
