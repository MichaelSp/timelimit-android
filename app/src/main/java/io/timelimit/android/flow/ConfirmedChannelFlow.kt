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
package io.timelimit.android.flow

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlin.coroutines.CoroutineContext

fun <T> confirmedChannelFlow(block: suspend ConfirmedChannelFlowProducer<T>.() -> Unit) = flow {
    val job = Job()
    val sendMutex = Mutex()
    val channel = Channel<T>(1, onUndeliveredElement = { sendMutex.unlock() })

    val producer = object: ConfirmedChannelFlowProducer<T> {
        override suspend fun deliver(value: T) {
            sendMutex.lock()

            channel.send(value)
        }

        override val coroutineContext: CoroutineContext
            get() = job
    }

    producer.launch (start = CoroutineStart.ATOMIC) {
        try {
            producer.block()
        } finally {
            channel.close()
        }
    }

    try {
        channel.consumeEach { item ->
            try {
                emit(item)
            } finally {
                sendMutex.unlock()
            }
        }
    } finally {
        job.cancelAndJoin()
    }
}

interface ConfirmedChannelFlowProducer<T>: CoroutineScope {
    suspend fun deliver(value: T)
}