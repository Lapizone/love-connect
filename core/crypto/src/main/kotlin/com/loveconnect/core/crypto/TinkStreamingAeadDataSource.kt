package com.loveconnect.core.crypto

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.channels.SeekableByteChannel
import java.nio.file.StandardOpenOption

/**
 * Hardened Jetpack Media3 (ExoPlayer) DataSource backed by Google Tink's seekable AES-256-GCM-HKDF channel:
 *  - Validates `file` scheme and canonical containment inside `allowedVaultRoot` (if provided).
 *  - Throws standard Media3 `ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE` on out-of-range seeks and clamps `dataSpec.length`.
 *  - Loops on 0-byte Tink segment-boundary reads (returns `C.RESULT_END_OF_INPUT` ONLY on `< 0`).
 *  - Defensively clones key & AAD and closes channels safely without FD leaks.
 */
@UnstableApi
class TinkStreamingAeadDataSource(
    fileKey: ByteArray,
    aad: ByteArray,
    private val allowedVaultRoot: File? = null,
) : BaseDataSource(/* isNetwork = */ false) {

    private val keyCopy: ByteArray = fileKey.copyOf()
    private val aadCopy: ByteArray = aad.copyOf()

    private var currentUri: Uri? = null
    private var rawChannel: FileChannel? = null
    private var decryptChannel: SeekableByteChannel? = null
    private var bytesRemaining: Long = C.LENGTH_UNSET.toLong()
    private var opened = false

    override fun open(dataSpec: DataSpec): Long {
        transferInitializing(dataSpec)
        currentUri = dataSpec.uri
        if (dataSpec.uri.scheme != "file") {
            throw IOException("Unsupported URI scheme for encrypted media: ${dataSpec.uri.scheme}")
        }
        val path = dataSpec.uri.path ?: throw IOException("Encrypted media URI missing file path")
        val file = File(path).canonicalFile
        if (allowedVaultRoot != null && !file.toPath().startsWith(allowedVaultRoot.canonicalFile.toPath())) {
            throw IOException("Refusing to read encrypted media outside vault root")
        }
        if (!file.exists()) throw IOException("Encrypted media file not found")
        if (dataSpec.position < 0) {
            throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
        }

        try {
            val fileChannel = FileChannel.open(file.toPath(), StandardOpenOption.READ)
            rawChannel = fileChannel
            val streaming = CoupleCryptoEngine.createStreamingAead(keyCopy)
            val decChannel = streaming.newSeekableDecryptingChannel(fileChannel, aadCopy)
            decryptChannel = decChannel

            val plaintextLength = decChannel.size()
            if (dataSpec.position > plaintextLength) {
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
            decChannel.position(dataSpec.position)

            val available = plaintextLength - dataSpec.position
            bytesRemaining = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
                minOf(dataSpec.length, available)
            } else {
                available
            }

            opened = true
            transferStarted(dataSpec)
            return bytesRemaining
        } catch (e: DataSourceException) {
            close()
            throw e
        } catch (e: Exception) {
            close()
            throw IOException("Failed to open encrypted media stream", e)
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT
        val channel = decryptChannel ?: throw IOException("DataSource not open")

        val toRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }

        val byteBuffer = ByteBuffer.wrap(buffer, offset, toRead)
        var readCount: Int
        var zeroReadSpins = 0
        while (true) {
            readCount = channel.read(byteBuffer)
            if (readCount != 0) break
            // Tink SeekableDecryptingChannel legitimately returns 0 on segment boundary load
            zeroReadSpins++
            if (zeroReadSpins > 64) {
                throw IOException("Encrypted stream stalled returning zero bytes")
            }
        }
        if (readCount < 0) return C.RESULT_END_OF_INPUT

        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= readCount
        }
        bytesTransferred(readCount)
        return readCount
    }

    override fun getUri(): Uri? = currentUri

    override fun close() {
        currentUri = null
        try {
            runCatching { decryptChannel?.close() }
            runCatching { rawChannel?.close() }
        } finally {
            decryptChannel = null
            rawChannel = null
            if (opened) {
                opened = false
                transferEnded()
            }
        }
    }

    class Factory(
        fileKey: ByteArray,
        aad: ByteArray,
        private val allowedVaultRoot: File? = null,
    ) : DataSource.Factory {
        private val factoryKeyCopy: ByteArray = fileKey.copyOf()
        private val factoryAadCopy: ByteArray = aad.copyOf()

        override fun createDataSource(): DataSource =
            TinkStreamingAeadDataSource(factoryKeyCopy, factoryAadCopy, allowedVaultRoot)
    }
}
