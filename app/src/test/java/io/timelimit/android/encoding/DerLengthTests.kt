/*
 * TimeLimit Copyright <C> 2019 - 2026 Jonas Lochmann
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation version 3 of the License.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program. If not, see <https://www.gnu.org/licenses/>.
 */
package io.timelimit.android.encoding

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

class DerLengthTests {
    @Test
    fun testDerLengths() {
        for (length in 0L..1000L) {
            val reencodedLength = reencodeLength(length)

            assertEquals(length, reencodedLength)
        }
    }

    fun reencodeLength(length: Long): Long {
        val data = ByteArrayOutputStream().also { stream ->
            OutputStreamDerWriter(stream).also { writer ->
                writer.writeLength(length)
            }
        }.toByteArray()

        ByteArrayInputStream(data).use { stream ->
            InputStreamDerReader.fromStream(stream).let { reader ->
                return reader.readLength()
            }
        }
    }
}
