package com.langlog.app

import android.content.res.AssetManager
import java.io.EOFException
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.security.MessageDigest
import java.util.zip.Inflater

// Reads the site's files from assets/site.pack, the one file the build writes the whole site into
// (its format is in research-aide tools/mobile_app.py; the sizes below repeat it there).
// The pack is stored uncompressed in the APK (noCompress in app/build.gradle.kts), so it can be
// read at any offset without unpacking it first.
class SitePack(assets: AssetManager) {
    private val file = assets.openFd(FILE)
    private val channel: FileChannel = FileInputStream(file.fileDescriptor).channel
    private val count: Int
    private val index: ByteBuffer

    init {
        val header = read(0, HEADER_BYTES)
        val magic = ByteArray(MAGIC.size)
        header.get(magic)
        check(magic.contentEquals(MAGIC)) { "$FILE is not a site pack" }
        count = header.int
        index = read(HEADER_BYTES.toLong(), count * ENTRY_BYTES)
    }

    // The file at `path` (relative to the site root, such as "family/index.html"), or null.
    fun get(path: String): ByteArray? {
        val digest = MessageDigest.getInstance("SHA-256").digest(path.toByteArray())
        val key = ByteBuffer.wrap(digest).long
        var low = 0
        var high = count - 1
        while (low <= high) {
            val middle = (low + high) ushr 1
            val order = java.lang.Long.compareUnsigned(index.getLong(middle * ENTRY_BYTES), key)
            when {
                order < 0 -> low = middle + 1
                order > 0 -> high = middle - 1
                else -> return entry(middle * ENTRY_BYTES)
            }
        }
        return null
    }

    private fun entry(at: Int): ByteArray {
        val offset = index.getLong(at + KEY_BYTES)
        val stored = index.getInt(at + KEY_BYTES + OFFSET_BYTES)
        val size = index.getInt(at + KEY_BYTES + OFFSET_BYTES + LENGTH_BYTES)
        // Raw DEFLATE ("nowrap") needs one extra byte after the data (Inflater documentation).
        val input = ByteArray(stored + 1)
        read(offset, stored).get(input, 0, stored)
        val inflater = Inflater(true)
        val output = ByteArray(size)
        try {
            inflater.setInput(input)
            var done = 0
            while (done < size) {
                val n = inflater.inflate(output, done, size - done)
                if (n == 0 && (inflater.finished() || inflater.needsInput())) break
                done += n
            }
            check(done == size) { "$FILE is damaged" }
        } finally {
            inflater.end()
        }
        return output
    }

    private fun read(at: Long, size: Int): ByteBuffer {
        val buffer = ByteBuffer.allocate(size)
        while (buffer.hasRemaining()) {
            val n = channel.read(buffer, file.startOffset + at + buffer.position())
            if (n < 0) throw EOFException(FILE)
        }
        buffer.flip()
        return buffer
    }

    companion object {
        // Where the build puts the pack, under assets/.
        const val FILE = "site.pack"
        private val MAGIC = "SITEPAK1".toByteArray()
        private const val KEY_BYTES = 8
        private const val OFFSET_BYTES = 8
        private const val LENGTH_BYTES = 4
        private const val HEADER_BYTES = 8 + 4
        private const val ENTRY_BYTES = KEY_BYTES + OFFSET_BYTES + LENGTH_BYTES + LENGTH_BYTES
    }
}
