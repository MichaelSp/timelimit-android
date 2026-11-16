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
package io.timelimit.android.sync

import android.util.Log
import android.widget.Toast
import androidx.lifecycle.asFlow
import io.timelimit.android.BuildConfig
import io.timelimit.android.R
import io.timelimit.android.async.Threads
import io.timelimit.android.coroutines.executeAndWait
import io.timelimit.android.coroutines.runAsync
import io.timelimit.android.flow.SynchronousBroadcastFlow
import io.timelimit.android.flow.confirmedChannelFlow
import io.timelimit.android.flow.toPersistentStateFlow
import io.timelimit.android.livedata.*
import io.timelimit.android.logic.AppLogic
import io.timelimit.android.logic.ServerLogic
import io.timelimit.android.logic.crypto.CryptoSyncLogic
import io.timelimit.android.sync.actions.apply.UploadActionsUtil
import io.timelimit.android.sync.network.ClientDataStatus
import io.timelimit.android.sync.network.ServerPing
import io.timelimit.android.sync.network.api.UnauthorizedHttpError
import io.timelimit.android.ui.IsAppInForeground
import io.timelimit.android.work.SyncInBackgroundWorker
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.DelicateCoroutinesApi
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.*

class SyncUtil (private val logic: AppLogic) {
    companion object {
        private val random: Random by lazy { Random() }
        private const val LOG_TAG = "SyncUtil"
        private val appVersion = BuildConfig.VERSION_CODE.toString()
    }

    object SyncRequest {
        enum class Priority(val level: Int) {
            VeryUnimportant(0),
            Unimportant(1),
            Important(2),
            ImportantEnqueueForOffline(3),
        }
    }

    sealed class SyncEvent {
        object SyncStarted: SyncEvent()
        class SyncFailed(val exception: Exception): SyncEvent()
        object SyncSucceeded: SyncEvent()
    }

    private val syncEvents = SynchronousBroadcastFlow<SyncEvent>()
    private val upload = UploadActionsUtil(
            database = logic.database,
            syncConflictHandler = {
                Toast.makeText(logic.context, R.string.sync_status_conflict_toast, Toast.LENGTH_SHORT).show()
            }
    )

    private val syncRequestInternal = MutableStateFlow<SyncRequest.Priority?>(null)
    val syncRequest: StateFlow<SyncRequest.Priority?> = syncRequestInternal
    private val isSyncingLock = Mutex()
    @OptIn(DelicateCoroutinesApi::class)
    val lastSyncException = syncEvents.transform { event ->
        if (event is SyncEvent.SyncSucceeded) emit(null)
        else if (event is SyncEvent.SyncFailed) emit(event.exception)
    }.toPersistentStateFlow(null)
    @OptIn(DelicateCoroutinesApi::class)
    val lastSyncLongAgo = confirmedChannelFlow {
        var lastTask: Job? = null

        suspend fun restartTimer() {
            deliver(false)

            lastTask?.cancelAndJoin()

            lastTask = launch {
                logic.timeApi.sleep(1000 * 60 * 10) // 10 minutes

                deliver(true)
            }
        }

        try {
            restartTimer()

            syncEvents.collect { syncEvent ->
                if (syncEvent is SyncEvent.SyncSucceeded) restartTimer()
            }
        } finally {
            lastTask?.cancelAndJoin()
        }
    }.toPersistentStateFlow(false)
    val isSyncing = liveDataFromFunction (pollInterval = 100) { isSyncingLock.isLocked }

    init {
        runAsync {
            wipeCacheIfUpdated()

            // only one request per 30 seconds on average
            val overloadProtectionBucket = TokenBucket(
                timeApi = logic.timeApi,
                interval = 30 * 1000,
                tokenPerInterval = 1,
                maxTokens = 30,
                startTokens = 30
            )

            val burstLimitTokenBucket = TokenBucket(
                timeApi = logic.timeApi,
                interval = 2500,
                tokenPerInterval = 1,
                maxTokens = 3,
                startTokens = 1
            )

            while (true) {
                if (BuildConfig.DEBUG) {
                    Log.d(LOG_TAG, "wait until sync should happen")
                }

                overloadProtectionBucket.consume()

                // this will keep the request if it is upgraded while executing this line
                val reason = waitUntilSyncRequestMatches().also {
                    syncRequestInternal.compareAndSet(it, null)
                }

                syncEvents.emit(SyncEvent.SyncStarted)

                try {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "do sync now for priority $reason")
                    }

                    doSync()

                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "sync done - force pause")
                    }

                    SyncInBackgroundWorker.deschedule(logic.context)

                    syncEvents.emit(SyncEvent.SyncSucceeded)

                    // wait 2.5 seconds before the next sync but permit bursts
                    burstLimitTokenBucket.consume()
                } catch (ex: Exception) {
                    syncEvents.emit(SyncEvent.SyncFailed(ex))

                    if (BuildConfig.DEBUG) {
                        Log.w(LOG_TAG, "sync failed", ex)
                    }

                    requestSync(SyncRequest.Priority.Important)

                    // wait 10 to 15 seconds before retrying
                    logic.timeApi.sleep(10 * 1000 + random.nextInt(5 * 1000).toLong())
                }
            }
        }
    }

    fun requestSync(priority: SyncRequest.Priority) {
        if (BuildConfig.DEBUG) {
            Log.d(LOG_TAG, "request sync with priority $priority")
        }

        while (true) {
            val oldRequest = syncRequestInternal.value

            if (oldRequest != null && oldRequest.level >= priority.level) break

            if (!syncRequestInternal.compareAndSet(oldRequest, priority)) continue

            if (priority.level >= SyncRequest.Priority.ImportantEnqueueForOffline.level) {
                SyncInBackgroundWorker.enqueueDelayed(logic.context)
            }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    private suspend fun waitUntilSyncRequestMatches(): SyncRequest.Priority {
        val baseConditionApplies = logic.isConnected.asFlow().combine(logic.enable.asFlow()) { a, b ->
            a && b
        }

        return syncRequestInternal.transformLatest { request ->
            when (request) {
                null -> {/* trigger never */}
                SyncRequest.Priority.VeryUnimportant -> {
                    baseConditionApplies.combine(lastSyncLongAgo) { a, b ->
                        a && b
                    }.first { it }

                    emit(request)
                }
                SyncRequest.Priority.Unimportant -> {
                    baseConditionApplies.combine(IsAppInForeground.isRunning.asFlow()) { a, b ->
                        a && b
                    }.first { it }

                    emit(request)
                }
                SyncRequest.Priority.Important, SyncRequest.Priority.ImportantEnqueueForOffline -> {
                    baseConditionApplies.first { it }

                    emit(request)
                }
            }
        }.first()
    }

    suspend fun requestImportantSyncAndWait() {
        coroutineScope {
            launch(start = CoroutineStart.ATOMIC) {
                syncEvents
                    .dropWhile { it !is SyncEvent.SyncStarted }
                    .dropWhile { it !is SyncEvent.SyncSucceeded }
                    .first()
            }

            requestSync(SyncRequest.Priority.Important)
        }
    }

    suspend fun doSync() {
        isSyncingLock.withLock {
            val server = logic.serverLogic.getServerConfigCoroutine()

            if (!server.hasAuthToken) {
                // no sync enabled

                throw SyncingDisabledException()
            }

            try {
                doSyncRoundRetryOnNewActions(server)

                logic.syncNotificationLogic.sync(forceUiSync = false)
            } catch (ex: UnauthorizedHttpError) {
                if (BuildConfig.DEBUG) {
                    Log.d(LOG_TAG, "authentication error, check if reset should happen")
                }

                if (server.api.isDeviceRemoved(server.deviceAuthToken)) {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "reset should happen")
                    }

                    logic.appSetupLogic.dangerousRemoteReset()
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "no reset should happen")
                    }

                    throw ex
                }
            }
        }
    }

    private suspend fun doSyncRoundRetryOnNewActions(server: ServerLogic.ServerConfig) {
        // retry two times
        for (i in 1..2) {
            try {
                doSyncRound(server = server)

                return
            } catch (ex: ApplyServerDataStatus.PendingSyncActionException) {
                if (BuildConfig.DEBUG) {
                    Log.d(LOG_TAG, "got new actions while receiving the status => retry")
                }

                delay(250)

                continue
            }
        }

        // and do not catch at the last time
        doSyncRound(server = server)
    }

    private suspend fun doSyncRound(server: ServerLogic.ServerConfig) {
        pushActions(server = server)
        pullStatus(server = server)
    }

    private suspend fun pushActions(server: ServerLogic.ServerConfig) {
        upload.uploadActions(server)
    }

    private suspend fun pullStatus(server: ServerLogic.ServerConfig) {
        val currentStatus = Threads.database.executeAndWait { ClientDataStatus.getClientDataStatusSync(logic.database) }
        val serverResponse = server.api.pullChanges(server.deviceAuthToken, currentStatus)
        val applyResult = ApplyServerDataStatus.applyServerDataStatusCoroutine(serverResponse, logic.database, logic.platformIntegration)
        ApplyServerDataStatus.postNotifications(applyResult, logic.platformIntegration)
        val cryptoResult = CryptoSyncLogic.postPullHook(logic.database, serverResponse.pendingKeyRequests, serverResponse.keyResponses)

        serverResponse.pings.filter { it.type == ServerPing.Type.Pong }.forEach { pong ->
            logic.currentDeviceLogic.handlePong(pong.deviceId, pong.token)
        }

        if (applyResult.didCreateNewActions or cryptoResult.didSendReplies) {
            if (BuildConfig.DEBUG) {
                Log.d(LOG_TAG, "request next sync")
            }

            requestSync(SyncRequest.Priority.Important)
        }
    }

    private suspend fun wipeCacheIfUpdated() {
        Threads.database.executeAndWait {
            logic.database.runInTransaction {
                if (logic.database.config().getLastAppVersionWhichSynced() != appVersion) {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "app update -> wipe cache")
                    }

                    UploadActionsUtil.deleteAllVersionNumbersSync(logic.database)

                    logic.database.config().setLastAppVersionWhichSynced(appVersion)
                } else {
                    if (BuildConfig.DEBUG) {
                        Log.d(LOG_TAG, "no app update -> keep cache")
                    }
                }
            }
        }
    }
}

class SyncingDisabledException: RuntimeException()
