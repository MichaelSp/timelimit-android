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

import androidx.lifecycle.asFlow
import io.timelimit.android.R
import io.timelimit.android.flow.Case
import io.timelimit.android.flow.splitConflated
import io.timelimit.android.logic.AppLogic
import io.timelimit.android.ui.model.BackStackItem
import io.timelimit.android.ui.model.Screen
import io.timelimit.android.ui.model.State
import io.timelimit.android.ui.model.Title
import io.timelimit.android.ui.model.flow.Case
import io.timelimit.android.ui.model.flow.splitConflated
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.transform

object AboutHandling {
    fun handle(
        logic: AppLogic,
        state: Flow<State.About>,
        updateState: ((State.About) -> State) -> Unit,
        fragmentIds: MutableSet<Int>
    ) = state.splitConflated(
        Case.simple { state -> handleDiagnoseBattery(logic, state, updateMethod(updateState)) },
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

    private fun buildDiagnoseScreenBackStack(updateState: ((State.About.DiagnoseScreen.Sub) -> State) -> Unit) = listOf(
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
        BackStackItem(
            Title.StringResource(R.string.about_diagnose_title),
            action = {
                updateState { it.previousMain }
            }
        )
    )
}
