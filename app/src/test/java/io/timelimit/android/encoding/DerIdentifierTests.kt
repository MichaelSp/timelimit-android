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

class DerIdentifierTests {
    @Test
    fun testPrimitiveDerIdentifiers() {
        for (cls in listOf(
            DerIdentifier.Class.Universal,
            DerIdentifier.Class.Application,
            DerIdentifier.Class.ContextSpecific,
            DerIdentifier.Class.Private
        )) {
            // primitive is limited to 30
            for (number in 0L..30) {
                val identifier = DerIdentifier(
                    cls = cls,
                    pc = DerIdentifier.PrimitiveConstructed.Primitive,
                    number = number.toULong()
                )

                val reencodedValue = reencodeIdentifier(identifier)

                assertEquals(identifier, reencodedValue)
            }
        }
    }

    @Test
    fun testConstructedDerIdentifiers() {
        for (cls in listOf(
            DerIdentifier.Class.Universal,
            DerIdentifier.Class.Application,
            DerIdentifier.Class.ContextSpecific,
            DerIdentifier.Class.Private
        )) {
            for (number in 0L..1000L) {
                val identifier = DerIdentifier(
                    cls = cls,
                    pc = DerIdentifier.PrimitiveConstructed.Constructed,
                    number = number.toULong()
                )

                val reencodedValue = reencodeIdentifier(identifier)

                assertEquals(identifier, reencodedValue)
            }
        }
    }

    fun reencodeIdentifier(identifier: DerIdentifier): DerIdentifier {
        val data = ByteArrayOutputStream().also { stream ->
            OutputStreamDerWriter(stream).also { writer ->
                identifier.derEncode(writer)
            }
        }.toByteArray()

        ByteArrayInputStream(data).use { stream ->
            InputStreamDerReader.fromStream(stream).let { reader ->
                return DerIdentifier.derDecode(reader)
            }
        }
    }
}
