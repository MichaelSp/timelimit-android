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

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlin.coroutines.CoroutineContext

fun <T> confirmedChannelFlow(block: suspend ConfirmedChannelFlowProducer<T>.() -> Unit) = flow {
    val parentCoroutineContext = currentCoroutineContext()
    val job = Job()

    val channel = Channel<Pair<T, CompletableDeferred<Unit>>>(
        1,
        onUndeliveredElement = { it.second.completeExceptionally(CancellationException()) }
    )

    val producer = object: ConfirmedChannelFlowProducer<T> {
        override suspend fun deliver(value: T) {
            CompletableDeferred<Unit>().also { deferred ->
                channel.send(Pair(value, deferred))
            }.join()
        }

        override val coroutineContext: CoroutineContext
            get() = parentCoroutineContext + job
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
                emit(item.first)
            } finally {
                item.second.complete(Unit)
            }
        }
    } finally {
        job.cancelAndJoin()
    }
}

interface ConfirmedChannelFlowProducer<T>: CoroutineScope {
    suspend fun deliver(value: T)
}