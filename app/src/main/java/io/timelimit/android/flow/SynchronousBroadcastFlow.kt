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

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlinx.coroutines.flow.AbstractFlow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlin.concurrent.atomics.AtomicInt
import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.concurrent.atomics.decrementAndFetch
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume

@OptIn(ExperimentalCoroutinesApi::class)
class SynchronousBroadcastFlow<T>: AbstractFlow<T>() {
    internal sealed class SlotState {
        object Empty: SlotState()
        sealed class WaitingForValue: SlotState() {
            object Sync: WaitingForValue()
            class Async(val continuation: Continuation<Unit>): WaitingForValue()
        }
        sealed class WaitingForConsumption: SlotState() {
            object Sync: WaitingForConsumption()
        }
    }
    internal class Slot {
        @OptIn(ExperimentalAtomicApi::class)
        val state = AtomicReference<SlotState>(SlotState.Empty)
    }

    internal class Wrapper<T>(val value: T)

    private var slots = arrayOf(Slot())

    private var sendingValue: Wrapper<T>? = null
    private var finishSendingCallback: Runnable? = null
    @OptIn(ExperimentalAtomicApi::class)
    private val remainingReceivers = AtomicInt(0)

    private val sendMutex = Mutex()

    suspend fun emit(value: T) {
        sendMutex.lock()

        suspendCancellableCoroutine { continuation ->
            finishSendingCallback = Runnable {
                sendMutex.unlock()

                continuation.resume(Unit)
            }

            emitLocked(value)
        }
    }

    fun tryEmitAsync(value: T): Boolean = if (sendMutex.tryLock()) {
        finishSendingCallback = Runnable { sendMutex.unlock() }

        emitLocked(value)

        true
    } else false

    @OptIn(ExperimentalAtomicApi::class)
    private fun emitLocked(value: T) {
        sendingValue = Wrapper(value)

        // get the current snapshot
        val slots = slots

        if (!remainingReceivers.compareAndSet(0, slots.size)) {
            throw IllegalStateException()
        }

        var unusedRemainingReceivers = 0

        slots.forEach { slot ->
            while (true) {
                when (val state = slot.state.load()) {
                    SlotState.Empty -> {
                        unusedRemainingReceivers += 1

                        return@forEach
                    }
                    SlotState.WaitingForValue.Sync -> {
                        val newState = SlotState.WaitingForConsumption.Sync

                        if (slot.state.compareAndSet(state, newState)) {
                            return@forEach
                        }
                    }
                    is SlotState.WaitingForValue.Async -> {
                        val newState = SlotState.WaitingForConsumption.Sync

                        if (slot.state.compareAndSet(state, newState)) {
                            state.continuation.resume(Unit)

                            return@forEach
                        }
                    }
                    is SlotState.WaitingForConsumption -> throw IllegalStateException()
                }
            }
        }

        if (remainingReceivers.addAndFetch(-unusedRemainingReceivers) == 0) {
            finishEmit()
        }
    }

    private fun finishEmit() {
        val cb = finishSendingCallback

        sendingValue = null
        finishSendingCallback = null

        cb?.run()
    }

    @OptIn(ExperimentalStdlibApi::class, ExperimentalAtomicApi::class)
    override suspend fun collectSafely(collector: FlowCollector<T>) {
        var slot: Slot

        synchronized(this@SynchronousBroadcastFlow) {
            var slotIndex = 0

            while (true) {
                if (slotIndex >= slots.size) {
                    slots = slots.copyOf(slots.size * 2) { Slot() }
                }

                slot = slots[slotIndex]

                val slotState = slot.state.load()

                if (slotState is SlotState.Empty) {
                    if (
                        slot.state.compareAndSet(
                            slotState,
                            SlotState.WaitingForValue.Sync
                        )
                    ) break
                }

                slotIndex += 1
            }
        }

        try {
            while (true) {
                when (val state = slot.state.load()) {
                    is SlotState.Empty -> throw IllegalStateException()
                    is SlotState.WaitingForValue.Sync -> suspendCancellableCoroutine { continuation ->
                        val newState = SlotState.WaitingForValue.Async(continuation)

                        if (!slot.state.compareAndSet(state, newState)) {
                            continuation.resume(Unit)
                        }
                    }
                    is SlotState.WaitingForValue.Async -> throw IllegalStateException()
                    is SlotState.WaitingForConsumption.Sync -> {
                        try {
                            collector.emit(sendingValue!!.value)
                        } finally {
                            val newState = SlotState.WaitingForValue.Sync

                            if (!slot.state.compareAndSet(state, newState)) {
                                throw IllegalStateException()
                            }

                            if (remainingReceivers.decrementAndFetch() == 0) {
                                finishEmit()
                            }
                        }
                    }
                }
            }
        } finally {
            when (slot.state.exchange(SlotState.Empty)) {
                is SlotState.Empty -> throw IllegalStateException()
                is SlotState.WaitingForValue -> {/* nothing to do */}
                is SlotState.WaitingForConsumption -> {
                    if (remainingReceivers.decrementAndFetch() == 0) {
                        finishEmit()
                    }
                }
            }
        }
    }
}