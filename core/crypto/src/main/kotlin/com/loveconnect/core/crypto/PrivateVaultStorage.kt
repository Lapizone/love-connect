package com.loveconnect.core.crypto

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.loveconnect.core.common.model.VaultScope
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.StandardOpenOption

/**
 * Hardened Zero-Leakage Private Vault Storage:
 *  1. Strictly confined to `context.filesDir/vault_blobs/{scope}/` with `.nomedia` sentinels.
 *  2. Strict itemId regex validation + canonical directory containment (zero path traversal or collisions).
 *  3. Atomic write-to-tmp + move prevents corrupt/partial encrypted blobs on interruption.
 *  4. Memory-capped RAM decryption for images; explicit validated MediaStore export ONLY on user action.
 */
class PrivateVaultStorage(private val context: Context) {

    companion object {
        private val VALID_ITEM_ID = Regex("^[A-Za-z0-9_-]{1,64}$")
        private const val MAX_RAM_DECRYPT_BYTES = 25 * 1024 * 1024 // 25 MB safety cap

        /**
         * Atomically encrypts [source] to [target] with AES-256-GCM-HKDF StreamingAead and fsyncs
         * the open file descriptor BEFORE closing (Tink's encrypting stream closes its wrapped stream
         * on close(), so we guard with a fast non-closing FilterOutputStream).
         */
        fun encryptStreamAtomically(
            source: InputStream,
            target: File,
            fileKey: ByteArray,
            aad: ByteArray,
        ): File {
            require(aad.isNotEmpty()) { "Vault AAD must be non-empty" }
            target.parentFile?.mkdirs()
            val tmpFile = File(target.parentFile, "${target.name}.tmp")
            val streaming = CoupleCryptoEngine.createStreamingAead(fileKey)

            try {
                FileOutputStream(tmpFile).use { fos ->
                    val nonClosingFos = object : FilterOutputStream(fos) {
                        override fun write(b: ByteArray, off: Int, len: Int) {
                            out.write(b, off, len)
                        }

                        override fun close() {
                            out.flush()
                        }
                    }
                    streaming.newEncryptingStream(nonClosingFos, aad).use { encOut ->
                        source.copyTo(encOut, bufferSize = 64 * 1024)
                    }
                    fos.flush()
                    fos.fd.sync()
                }
                try {
                    Files.move(
                        tmpFile.toPath(),
                        target.toPath(),
                        StandardCopyOption.REPLACE_EXISTING,
                        StandardCopyOption.ATOMIC_MOVE,
                    )
                } catch (_: Exception) {
                    Files.move(tmpFile.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
                return target
            } catch (t: Throwable) {
                runCatching { tmpFile.delete() }
                throw t
            }
        }
    }

    val vaultRoot: File
        get() = File(context.filesDir, "vault_blobs").apply {
            if (!exists()) mkdirs()
            ensureNoMediaMarker(this)
        }

    fun isContainedInVault(file: File): Boolean {
        val rootCanon = vaultRoot.canonicalFile.toPath()
        val fileCanon = file.canonicalFile.toPath()
        return fileCanon.startsWith(rootCanon)
    }

    fun blobFileFor(scope: VaultScope, itemId: String): File {
        require(VALID_ITEM_ID.matches(itemId)) { "Invalid vault item ID" }
        val dir = File(vaultRoot, scope.name.lowercase()).apply {
            if (!exists()) mkdirs()
            ensureNoMediaMarker(this)
        }
        val candidate = File(dir, "lc_$itemId.lcvault")
        require(isContainedInVault(candidate)) { "Resolved vault path escapes vault root" }
        return candidate
    }

    /**
     * Atomically encrypts an incoming stream into a private `.lcvault` blob using Tink StreamingAead.
     */
    fun encryptStreamToVault(
        source: InputStream,
        scope: VaultScope,
        itemId: String,
        fileKey: ByteArray,
        aad: ByteArray,
    ): File {
        require(aad.isNotEmpty()) { "Vault AAD must be non-empty" }
        val target = blobFileFor(scope, itemId)
        return encryptStreamAtomically(source, target, fileKey, aad)
    }

    /**
     * Opens a seekable Tink StreamingAead decrypting channel over an encrypted Vault file.
     * Closing the returned channel also closes the underlying FileChannel.
     */
    fun openSeekableDecryptingChannel(
        encryptedFile: File,
        fileKey: ByteArray,
        aad: ByteArray,
    ): SeekableByteChannel {
        require(isContainedInVault(encryptedFile)) { "Refusing to read outside vault root" }
        require(aad.isNotEmpty()) { "Vault AAD must be non-empty" }
        val fileChannel = FileChannel.open(encryptedFile.toPath(), StandardOpenOption.READ)
        return try {
            val streaming = CoupleCryptoEngine.createStreamingAead(fileKey)
            val decChannel = streaming.newSeekableDecryptingChannel(fileChannel, aad)
            object : SeekableByteChannel {
                override fun read(dst: ByteBuffer): Int = decChannel.read(dst)
                override fun write(src: ByteBuffer): Int = throw UnsupportedOperationException("Read-only")
                override fun position(): Long = decChannel.position()
                override fun position(newPosition: Long): SeekableByteChannel {
                    decChannel.position(newPosition)
                    return this
                }
                override fun size(): Long = decChannel.size()
                override fun truncate(size: Long): SeekableByteChannel = throw UnsupportedOperationException("Read-only")
                override fun isOpen(): Boolean = decChannel.isOpen
                override fun close() {
                    try {
                        decChannel.close()
                    } finally {
                        fileChannel.close()
                    }
                }
            }
        } catch (t: Throwable) {
            runCatching { fileChannel.close() }
            throw t
        }
    }

    /**
     * Decrypts a vault image strictly into volatile RAM (capped to avoid OOM on large videos).
     */
    fun decryptToMemoryBytes(
        encryptedFile: File,
        fileKey: ByteArray,
        aad: ByteArray,
        maxBytes: Int = MAX_RAM_DECRYPT_BYTES,
    ): ByteArray {
        require(isContainedInVault(encryptedFile)) { "Refusing to read outside vault root" }
        require(aad.isNotEmpty()) { "Vault AAD must be non-empty" }
        val streaming = CoupleCryptoEngine.createStreamingAead(fileKey)
        val out = ByteArrayOutputStream()
        val buf = ByteArray(64 * 1024)
        var total = 0
        FileInputStream(encryptedFile).use { fis ->
            streaming.newDecryptingStream(fis, aad).use { decIn ->
                while (true) {
                    val read = decIn.read(buf)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) {
                        throw IOException("Decrypted media exceeds $maxBytes byte RAM limit")
                    }
                    out.write(buf, 0, read)
                }
            }
        }
        return out.toByteArray()
    }

    /**
     * Explicit user-triggered export to Android Device Gallery (MediaStore).
     * Never called automatically. Rejects non-image/video MIME types and cleans up on any error.
     */
    fun exportToDeviceGallery(
        encryptedFile: File,
        fileKey: ByteArray,
        aad: ByteArray,
        displayName: String,
        mimeType: String,
    ): Uri {
        require(isContainedInVault(encryptedFile)) { "Refusing to export outside vault root" }
        val isImage = mimeType.startsWith("image/")
        val isVideo = mimeType.startsWith("video/")
        require(isImage || isVideo) { "Unsupported export MIME type: $mimeType" }

        val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_").take(80).ifBlank {
            if (isVideo) "LoveConnect_video.mp4" else "LoveConnect_photo.jpg"
        }

        // For images within RAM cap, authenticate full ciphertext BEFORE writing a single byte to MediaStore
        val preAuthImageBytes = if (isImage && encryptedFile.length() <= MAX_RAM_DECRYPT_BYTES) {
            decryptToMemoryBytes(encryptedFile, fileKey, aad)
        } else {
            null
        }

        val collection = if (isVideo) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            }
        } else {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            } else {
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            }
        }

        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, safeName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relDir = if (isVideo) {
                    "${Environment.DIRECTORY_MOVIES}/LoveConnect"
                } else {
                    "${Environment.DIRECTORY_PICTURES}/LoveConnect"
                }
                put(MediaStore.MediaColumns.RELATIVE_PATH, relDir)
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        }

        val resolver = context.contentResolver
        val uri = resolver.insert(collection, values)
            ?: throw IOException("Failed to create MediaStore gallery entry")

        try {
            val mediaOut = resolver.openOutputStream(uri)
                ?: throw IOException("Failed to open MediaStore output stream")
            mediaOut.use { out ->
                if (preAuthImageBytes != null) {
                    out.write(preAuthImageBytes)
                } else {
                    val streaming = CoupleCryptoEngine.createStreamingAead(fileKey)
                    FileInputStream(encryptedFile).use { fis ->
                        streaming.newDecryptingStream(fis, aad).use { decIn ->
                            decIn.copyTo(out, bufferSize = 64 * 1024)
                        }
                    }
                }
                out.flush()
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            }
            return uri
        } catch (t: Throwable) {
            runCatching { resolver.delete(uri, null, null) }
            throw t
        }
    }

    fun deleteBlob(scope: VaultScope, itemId: String): Boolean {
        val f = blobFileFor(scope, itemId)
        return !f.exists() || f.delete()
    }

    private fun ensureNoMediaMarker(dir: File) {
        val marker = File(dir, ".nomedia")
        if (!marker.exists()) {
            runCatching { marker.createNewFile() }
        }
    }
}
