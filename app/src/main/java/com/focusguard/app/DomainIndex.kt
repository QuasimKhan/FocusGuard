package com.focusguard.app

import java.io.DataInputStream
import java.io.InputStream
import java.util.zip.CRC32

/** Sorted ASCII names. The only long-lived allocations are the text and its offsets. */
internal class DomainIndex private constructor(
    private val text: ByteArray,
    private val offsets: IntArray
) : AbstractSet<String>() {
    override val size: Int get() = offsets.size - 1

    override fun contains(element: String): Boolean {
        var low = 0
        var high = size - 1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val result = compare(mid, element)
            when {
                result < 0 -> low = mid + 1
                result > 0 -> high = mid - 1
                else -> return true
            }
        }
        return false
    }

    private fun compare(index: Int, key: String): Int {
        val start = offsets[index]
        val length = offsets[index + 1] - start
        for (i in 0 until minOf(length, key.length)) {
            val diff = text[start + i].toInt() - key[i].code
            if (diff != 0) return diff
        }
        return length - key.length
    }

    override fun iterator(): Iterator<String> = (0 until size).asSequence().map { i ->
        String(text, offsets[i], offsets[i + 1] - offsets[i], Charsets.US_ASCII)
    }.iterator()

    companion object {
        fun read(input: InputStream): DomainIndex {
            val stream = DataInputStream(input)
            require(stream.readInt() == 0x46474431) // FGD1
            val count = stream.readInt()
            val bytes = stream.readInt()
            val checksum = stream.readInt()
            require(count in 1..1_000_000 && bytes in count..16_777_216)
            val lengths = ByteArray(count)
            stream.readFully(lengths)
            val offsets = IntArray(count + 1)
            for (index in lengths.indices) {
                val length = lengths[index].toInt() and 0xff
                require(length in 1..253)
                offsets[index + 1] = offsets[index] + length
            }
            require(offsets.last() == bytes)
            val text = ByteArray(bytes)
            stream.readFully(text)
            require(stream.read() == -1)
            require(CRC32().apply { update(lengths); update(text) }.value.toInt() == checksum)
            return DomainIndex(text, offsets)
        }
    }
}
