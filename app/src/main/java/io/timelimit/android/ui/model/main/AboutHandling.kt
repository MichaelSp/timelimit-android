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
package io.timelimit.android.ui.model.main

import androidx.compose.material.SnackbarHostState
import androidx.lifecycle.asFlow
import androidx.lifecycle.map
import androidx.paging.Pager
import androidx.paging.PagingConfig
import androidx.paging.cachedIn
import io.timelimit.android.R
import io.timelimit.android.async.Threads
import io.timelimit.android.coroutines.executeAndWait
import io.timelimit.android.flow.Case
import io.timelimit.android.flow.splitConflated
import io.timelimit.android.logic.AppLogic
import io.timelimit.android.sync.SyncUtil
import io.timelimit.android.sync.actions.apply.UploadActionsUtil
import io.timelimit.android.ui.diagnose.DiagnoseClockScreenContent
import io.timelimit.android.ui.diagnose.DiagnoseConnectionScreenContent
import io.timelimit.android.ui.diagnose.DiagnoseExitReasonScreenContent
import io.timelimit.android.ui.diagnose.DiagnoseExperimentalFlagScreenContent
import io.timelimit.android.ui.diagnose.DiagnoseMainScreenContent
import io.timelimit.android.ui.diagnose.DiagnoseSyncScreenContent
import io.timelimit.android.ui.diagnose.exception.ErrorDialog
import io.timelimit.android.ui.diagnose.exception.ExceptionUtil
import io.timelimit.android.ui.model.AuthenticationModelApi
import io.timelimit.android.ui.model.BackStackItem
import io.timelimit.android.ui.model.Screen
import io.timelimit.android.ui.model.State
import io.timelimit.android.ui.model.Title
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.Boolean
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds

object AboutHandling {
    fun handle(
        logic: AppLogic,
        state: Flow<State.About>,
        updateState: ((State.About) -> State) -> Unit,
        auth: AuthenticationModelApi,
        fragmentIds: MutableSet<Int>
    ) = state.splitConflated(
        Case.simple { state -> handleDiagnoseMain(logic, state, updateMethod(updateState)) },
        Case.simple { state -> handleDiagnoseBattery(logic, state, updateMethod(updateState)) },
        Case.simple { state -> handleDiagnoseClock(logic, state, updateMethod(updateState)) },
        Case.simple { state -> handleDiagnoseConnection(logic, state, updateMethod(updateState), scope) },
        Case.simple { state -> handleDiagnoseExperimentalFlags(logic, state, updateMethod(updateState), scope, auth) },
        Case.simple { state -> handleDiagnoseExitReasons(logic, state, updateMethod(updateState)) },
        Case.simple { state -> handleDiagnoseCrypto(logic, state, updateMethod(updateState), scope) },
        Case.simple { state -> handleDiagnoseSync(logic, state, updateMethod(updateState), scope) },
        Case.simple { state -> handleLegacy(state, updateState, fragmentIds) },
    )

    private fun handleLegacy(
        state: Flow<State.About>,
        updateState: ((State.About) -> State) -> Unit,
        fragmentIds: MutableSet<Int>
    ): Flow<Screen> = state.transform {
        fragmentIds.add(it.containerId)

        val baseBackStack = listOf(
            BackStackItem(
                Title.StringResource(R.string.main_tab_overview),
                action = {
                    updateState { it.previousOverview }
                }
            )
        )

        val finalBackStack = when (it) {
            is State.About.Main -> baseBackStack
            is State.About.Sub -> {
                val baseBackStack = baseBackStack + listOf(
                    BackStackItem(
                        Title.StringResource(R.string.main_tab_about),
                        action = {
                            updateState {
                                if (it is State.About.Sub) it.previousAbout
                                else it
                            }
                        }
                    )
                )

                if (it is State.About.DiagnoseScreen.Sub) {
                    baseBackStack + listOf(
                        BackStackItem(
                            Title.StringResource(R.string.about_diagnose_title),
                            action = {
                                updateState {
                                    if (it is State.About.DiagnoseScreen.Sub) it.previousMain
                                    else it
                                }
                            }
                        )
                    )
                } else baseBackStack
            }
        }

        emit(Screen.FragmentScreen(
            it, it.toolbarIcons, it.toolbarOptions, it,
            finalBackStack
        ))
    }

    private fun handleDiagnoseMain(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Main>,
        updateState: ((State.About.DiagnoseScreen.Main) -> State) -> Unit
    ): Flow<Screen> {
        val backStack = buildAboutScreenBackStack(updateState)

        val exceptionLive = logic.backgroundTaskLogic.lastLoopException.asFlow()

        return stateLive.combine(exceptionLive) { state, exception ->
            val content = DiagnoseMainScreenContent(
                systemClock = { updateState { State.About.DiagnoseScreen.Clock(it) } },
                connectionStatus = { updateState { State.About.DiagnoseScreen.Connection(it) } },
                synchronisation = { updateState { State.About.DiagnoseScreen.Sync(it) } },
                cryptography = { updateState { State.About.DiagnoseScreen.Crypto(it) } },
                battery = { updateState { State.About.DiagnoseScreen.Battery(it) } },
                experimentalFlags = { updateState { State.About.DiagnoseScreen.ExperimentalFlags(it) } },
                backgroundTaskException = exception?.let { err -> {
                    updateState { it.copy(
                        exceptionDialog = ExceptionUtil.formatInterpreted(logic.context, err)
                    ) }
                }},
                exitReasons = { updateState { State.About.DiagnoseScreen.ExitReasons(it) } },
                dialog = state.exceptionDialog?.let { message ->
                    ErrorDialog(message) { updateState { it.copy(exceptionDialog = null) } }
                }
            )

            Screen.DiagnoseMainScreen(state, content, backStack)
        }
    }

    private fun handleDiagnoseBattery(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Battery>,
        updateState: ((State.About.DiagnoseScreen.Battery) -> State) -> Unit
    ): Flow<Screen> {
        val backStack = buildDiagnoseScreenBackStack(updateState)
        val batteryLive = logic.platformIntegration.getBatteryStatusLive().asFlow()

        return stateLive.combine(batteryLive) { state, battery ->
            Screen.DiagnoseBatteryScreen(state, battery, backStack)
        }
    }

    private fun handleDiagnoseClock(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Clock>,
        updateState: ((State.About.DiagnoseScreen.Clock) -> State) -> Unit
    ): Flow<Screen> {
        val backStack = buildDiagnoseScreenBackStack(updateState)

        val networkTimeEnabledLive = logic.realTimeLogic.shouldQueryTime.asFlow()

        val timeZoneLive = logic.deviceUserEntry.map { TimeZone.getTimeZone(it?.timeZone) ?: logic.timeApi.getSystemTimeZone() }.asFlow()

        val timeAndDurationSinceLastQueryLive = flow {
            while (true) {
                val time = logic.realTimeLogic.getCurrentTimeInMillis()
                val duration = logic.realTimeLogic.durationSinceLastSuccessfullyTimeSync

                emit(Pair(time, duration))

                delay(1.seconds)
            }
        }

        return combine(stateLive, networkTimeEnabledLive, timeAndDurationSinceLastQueryLive, timeZoneLive) { state, networkTimeEnabled, (time, durationSinceLastSuccessfullySync), timeZone ->
            val content = DiagnoseClockScreenContent(
                timeZone = timeZone,
                timestamp = time,
                networkTime = if (networkTimeEnabled) DiagnoseClockScreenContent.NetworkTime(
                    durationSinceLastSuccessfullySync = durationSinceLastSuccessfullySync,
                    requestSync = { logic.realTimeLogic.tryQueryTime() }
                ) else null
            )

            Screen.DiagnoseClockScreen(
                state,
                content,
                backStack
            )
        }
    }

    private fun handleDiagnoseConnection(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Connection>,
        updateState: ((State.About.DiagnoseScreen.Connection) -> State) -> Unit,
        scope: CoroutineScope
    ) = flow<Screen> {
        val backStack = buildDiagnoseScreenBackStack(updateState)
        val snackbarHostState = SnackbarHostState()

        val systemConnectionStatusLive = logic.networkStatus.status.asFlow()

        val isWebsocketConnectedLive = logic.isConnected.asFlow()

        val networkIdLive = flow {
            while (true) {
                emit(logic.platformIntegration.getCurrentNetworkId())

                delay(1.seconds)
            }
        }.distinctUntilChanged()

        val isTestRequestRunningLive = MutableStateFlow(false)

        var lastTestRequest: Job? = null

        fun processTestRequest() {
            if (isTestRequestRunningLive.compareAndSet(expect = false, update = true)) {
                lastTestRequest?.cancel()

                lastTestRequest = scope.launch {
                    val exception = try {
                        val pause = launch { delay(250.milliseconds) }

                        logic.serverLogic.getServerConfigCoroutine().api.getTimeInMillis()

                        pause.join()

                        null
                    } catch (ex: Exception) {
                        ex
                    } finally {
                        isTestRequestRunningLive.value = false
                    }

                    if (exception == null) snackbarHostState.showSnackbar(logic.context.getString(R.string.diagnose_connection_check_toast_good))
                    else updateState { it.copy(exceptionDialogContent = ExceptionUtil.formatInterpreted(logic.context, exception)) }
                }
            }
        }

        emitAll(combine(
            stateLive, systemConnectionStatusLive, isWebsocketConnectedLive, isTestRequestRunningLive, networkIdLive
        ) { state, systemStatus, isWebsocketConnected, isTestRequestRunning, networkId ->
            val content = DiagnoseConnectionScreenContent(
                systemStatus = systemStatus,
                isWebsocketConnected = isWebsocketConnected,
                testRequest = when (isTestRequestRunning) {
                    true -> DiagnoseConnectionScreenContent.TestRequest.Running
                    false -> DiagnoseConnectionScreenContent.TestRequest.Ready(::processTestRequest)
                },
                networkId = networkId,
                errorDialog = state.exceptionDialogContent?.let { error ->
                    ErrorDialog(error) { updateState { it.copy(exceptionDialogContent = null) } }
                }
            )

            Screen.DiagnoseConnectionScreen(
                state,
                content,
                backStack,
                snackbarHostState
            )
        })
   }

    private fun handleDiagnoseExperimentalFlags(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.ExperimentalFlags>,
        updateState: ((State.About.DiagnoseScreen.ExperimentalFlags) -> State) -> Unit,
        scope: CoroutineScope,
        auth: AuthenticationModelApi
    ): Flow<Screen.DiagnoseExperimentalFlagsScreen> = flow {
        val backStack = buildDiagnoseScreenBackStack(updateState)
        val snackbarHostState = SnackbarHostState()

        val flagsLive = logic.database.config().experimentalFlagsFlow

        fun launch(callback: suspend () -> Unit) {
            scope.launch {
                try {
                    callback()
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar(logic.context.getString(R.string.error_general))
                }
            }
        }

        val itemsLive = flagsLive.map { flags ->
            DiagnoseExperimentalFlagItem.items.map { item ->
                val isFlagSet = (flags and item.enableFlags) == item.enableFlags
                val isEnabled = item.enable(flags)

                suspend fun update(checked: Boolean) {
                    Threads.database.executeAndWait {
                        logic.database.runInTransaction {
                            if (checked) {
                                logic.database.config().setExperimentalFlag(item.enableFlags, true)

                                item.postEnableHook?.invoke(logic.database)
                            } else {
                                logic.database.config().setExperimentalFlag(item.disableFlags, false)
                            }
                        }
                    }
                }

                val check: ((Boolean) -> Unit)? = if (isEnabled) ({ checked ->
                    if (checked != isFlagSet) launch {
                        auth.doParentAuthentication()?.let { update(checked) }
                    }
                }) else null

                val settings = when (item.config) {
                    false -> null
                    true -> ({
                        launch {
                            if (auth.doParentAuthentication() == null) return@launch

                            val delay = Threads.database.executeAndWait {
                                logic.database.config().getHomescreenDelaySync()
                            }

                            updateState {
                                if (it.dialog == null) {
                                    it.copy(
                                        dialog = State.About.DiagnoseScreen.ExperimentalFlags.HomescreenDelayDialog(value = delay)
                                    )
                                } else it
                            }
                        }
                    })
                }

                DiagnoseExperimentalFlagScreenContent.Item(
                    label = item.label,
                    checked = isFlagSet,
                    check = check,
                    settings = settings
                )
            }
        }

        emitAll(stateLive.combine(itemsLive) { state, items ->
            val dialog = state.dialog?.let { dialog ->
                DiagnoseExperimentalFlagScreenContent.SliderDialog(
                    title = R.string.homescreen_delay_config_dialog_title,
                    description = R.string.homescreen_delay_config_dialog_text,
                    value = dialog.value,
                    min = 3,
                    max = 300,
                    modify = { newValue ->
                        updateState { oldState ->
                            oldState.copy(dialog = oldState.dialog?.copy(value = newValue))
                        }
                    },
                    cancel = {
                        updateState { oldState -> oldState.copy(dialog = null) }
                    },
                    save = {
                        updateState { oldState -> oldState.copy(dialog = null) }

                        launch {
                            if (auth.doParentAuthentication() == null) {
                                // will cause a snackbar

                                throw RuntimeException("missing authentication")
                            }

                            Threads.database.execute {
                                logic.database.config().setHomescreenDelaySync(state.dialog.value)
                            }
                        }
                    }
                )
            }

            Screen.DiagnoseExperimentalFlagsScreen(
                state = state,
                content = DiagnoseExperimentalFlagScreenContent(
                    items = items,
                    dialog = dialog
                ),
                backStack = backStack,
                snackbarHostState = snackbarHostState
            )
        })
    }

    private fun handleDiagnoseExitReasons(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.ExitReasons>,
        updateState: ((State.About.DiagnoseScreen.ExitReasons) -> State) -> Unit,
    ): Flow<Screen> {
        val backStack = buildDiagnoseScreenBackStack(updateState)

        val content = DiagnoseExitReasonScreenContent(
            logic.platformIntegration.getExitLog(0)
        )

        return stateLive.map { state ->
            Screen.DiagnoseExitReasonScreen(state, content, backStack)
        }
    }

    private fun handleDiagnoseCrypto(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Crypto>,
        updateState: ((State.About.DiagnoseScreen.Crypto) -> State) -> Unit,
        scope: CoroutineScope
    ): Flow<Screen> = flow {
        val backStack = buildDiagnoseScreenBackStack(updateState)
        val snackbarHostState = SnackbarHostState()

        fun launch(callback: suspend () -> Unit) {
            scope.launch {
                try {
                    callback()
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar(logic.context.getString(R.string.error_general))
                }
            }
        }

        val pager = Pager(
            config = PagingConfig(pageSize = 8),
            pagingSourceFactory = logic.database.cryptContainer().getDiagnoseData().asPagingSourceFactory()
        )

        val pagerFlow = pager.flow.cachedIn(scope)

        emitAll(stateLive.map { state ->
            Screen.DiagnoseCryptoScreen(
                state = state,
                content = pagerFlow,
                clearCache = {
                    launch {
                        Threads.database.executeAndWait {
                            logic.database.cryptContainer().resetDamagedContent()
                        }

                        snackbarHostState.showSnackbar(
                            logic.context.getString(
                                R.string.diagnose_sync_btn_clear_cache_toast
                            )
                        )
                    }
                },
                backStack = backStack,
                snackbarHostState = snackbarHostState
            )
        })
    }

    private fun handleDiagnoseSync(
        logic: AppLogic,
        stateLive: Flow<State.About.DiagnoseScreen.Sync>,
        updateState: ((State.About.DiagnoseScreen.Sync) -> State) -> Unit,
        scope: CoroutineScope
    ): Flow<Screen> = flow {
        val backStack = buildDiagnoseScreenBackStack(updateState)
        val snackbarHostState = SnackbarHostState()

        fun launch(callback: suspend () -> Unit) {
            scope.launch {
                try {
                    callback()
                } catch (_: Exception) {
                    snackbarHostState.showSnackbar(logic.context.getString(R.string.error_general))
                }
            }
        }

        val pager = Pager(
            config = PagingConfig(pageSize = 4),
            pagingSourceFactory = logic.database.pendingSyncAction().getAllPendingSyncActionsPaged().asPagingSourceFactory()
        )

        val pagerFlow = pager.flow.cachedIn(scope)

        val sync = logic.syncUtil

        emitAll(combine(
            stateLive, sync.isSyncing.asFlow(), sync.lastSyncException
        ) { state, isSyncing, lastSyncException ->
            val content = DiagnoseSyncScreenContent(
                list = pagerFlow,
                busy = isSyncing,
                dialog = state.exceptionDialog?.let { message ->
                    ErrorDialog(message) {
                        updateState { oldState ->
                            if (oldState.exceptionDialog == message) oldState.copy(exceptionDialog = null)
                            else oldState
                        }
                    }
                },
                clearCache = {
                    launch {
                        Threads.database.executeAndWait {
                            UploadActionsUtil.deleteAllVersionNumbersSync(logic.database, wipeCryptoRequests = true)
                        }

                        snackbarHostState.showSnackbar(
                            logic.context.getString(
                                R.string.diagnose_sync_btn_clear_cache_toast
                            )
                        )
                    }
                },
                requestSync = {
                    launch {
                        sync.requestSync(SyncUtil.SyncRequest.Priority.ImportantEnqueueForOffline)

                        snackbarHostState.showSnackbar(
                            logic.context.getString(
                                R.string.diagnose_sync_btn_request_sync_toast
                            )
                        )
                    }
                },
                showException = lastSyncException?.let { ex -> {
                    updateState { oldState ->
                        oldState.copy(exceptionDialog = ExceptionUtil.formatInterpreted(logic.context, ex))
                    }
                }}
            )

            Screen.DiagnoseSyncScreen(
                state = state,
                content = content,
                backStack = backStack,
                snackbarHostState = snackbarHostState
            )
        })
    }

    private fun buildAboutScreenBackStack(updateState: ((State.About.DiagnoseScreen) -> State) -> Unit) = listOf(
        BackStackItem(
            Title.StringResource(R.string.main_tab_overview),
            action = {
                updateState { it.previousOverview }
            }
        ),
        BackStackItem(
            Title.StringResource(R.string.main_tab_about),
            action = {
                updateState { it.previousAbout }
            }
        ),
    )

    private fun buildDiagnoseScreenBackStack(updateState: ((State.About.DiagnoseScreen.Sub) -> State) -> Unit) = buildAboutScreenBackStack(updateState) + listOf(
        BackStackItem(
            Title.StringResource(R.string.about_diagnose_title),
            action = {
                updateState { it.previousMain }
            }
        )
    )
}
