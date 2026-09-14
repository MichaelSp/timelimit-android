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

class DerIntegerTests {
    @Test
    fun testSmallNonNegativeIntegersEncoding() {
        for (number in 0L..300L) {
            val reencodedNumber = reencodeNumber(number)

            assertEquals(number, reencodedNumber)
        }
    }

    @Test
    fun testSmallNonPositiveIntegersEncoding() {
        for (number in 0L..300L) {
            val reencodedNumber = reencodeNumber(-number)

            assertEquals(-number, reencodedNumber)
        }
    }

    fun reencodeNumber(number: Long): Long {
        val data = ByteArrayOutputStream().also { stream ->
            OutputStreamDerWriter(stream).also { writer ->
                writer.writeInteger(number)
            }
        }.toByteArray()

        ByteArrayInputStream(data).use { stream ->
            InputStreamDerReader.fromStream(stream).let { reader ->
                return reader.readLong()
            }
        }
    }
}
