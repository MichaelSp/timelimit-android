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
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.consumeEach
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi

class CaseScope<LocalStateType>(
    val scope: CoroutineScope,
    val className: Class<LocalStateType>?
) {
    inline fun <SuperStateType, LocalStateType : SuperStateType> updateMethod(
        crossinline parent: ((SuperStateType) -> SuperStateType) -> Unit
    ): ((LocalStateType) -> SuperStateType) -> Unit = { request ->
        parent { oldState ->
            if (!scope.isActive) oldState
            else if (className != null && className.isInstance(oldState)) request(oldState as LocalStateType)
            else oldState
        }
    }

    fun <T> share(flow: Flow<T>): SharedFlow<T> = flow.shareIn(scope, SharingStarted.Lazily, 1)
}

class Case<T, R>(
    val className: Class<out Any>?,
    val key: (T) -> Any?,
    val producer: CaseScope<T>.(Flow<T>, Any?) -> Flow<R>
) {
    companion object {
        fun <T, R> nil(producer: CaseScope<Unit>.(Flow<Unit>) -> Flow<R>) = Case<T, R>(
            className = null,
            key = {}
        ) { flow, _ -> producer(this as CaseScope<Unit>, flow.map { Unit }) }

        inline fun <T, R, reified C : Any> simple(
            crossinline producer: CaseScope<C>.(Flow<C>) -> Flow<R>
        ) = Case<T, R>(
            className = C::class.java,
            key = {}
        ) { flow, _ -> producer(this as CaseScope<C>, flow as Flow<C>) }

        inline fun <T, R, reified C : Any, K> withKey(
            crossinline withKey: (C) -> K,
            crossinline producer: CaseScope<C>.(K, Flow<C>) -> Flow<R>
        ) = Case<T, R>(
            className = C::class.java,
            key = { withKey(it as C) }
        ) { flow, key -> producer(this as CaseScope<C>, key as K, flow as Flow<C>) }
    }

    internal fun doesMatch(value: Any?): Boolean = (className == null && value == null) || (className != null && className.isInstance(value))
}

internal class Context(val case: Any, val key: Any?, val job: Job, val input: Channel<Any?>) {
    fun close() {
        job.cancel()
        input.close()
    }
}

@OptIn(ExperimentalAtomicApi::class)
fun <T, R> Flow<T>.splitConflated(vararg cases: Case<T, R>): Flow<R> {
    val input = this

    // for the result, it is confirmed
    // for the input, it is not, because conflating would not work otherwise
    return confirmedChannelFlow {
        var currentJob: Context? = null

        try {
            input.collect { value ->
                val case = cases.first { it.doesMatch(value) }
                val key = case.key(value)

                val j = currentJob

                if (j?.case === case && j.key == key) {
                    j.input.send(value)
                } else {
                    currentJob?.close()

                    val input = Channel<Any?>(Channel.CONFLATED)

                    currentJob = Context(
                        case,
                        key,
                        launch (start = CoroutineStart.UNDISPATCHED) {
                            val scope = CaseScope(this, case.className as Class<T>?)
                            val observed = AtomicBoolean(false)

                            case.producer(
                                scope,
                                flow {
                                    if (!observed.compareAndSet(expectedValue = false, newValue = true)) {
                                        throw IllegalStateException("can not observe split conflated flow multiple times")
                                    }

                                    emit(value)

                                    input.consumeEach {
                                        emit(it as T)
                                    }
                                },
                                key
                            ).collect { deliver(it) }
                        },
                        input
                    )
                }
            }
        } finally {
            currentJob?.close()
        }
    }
}