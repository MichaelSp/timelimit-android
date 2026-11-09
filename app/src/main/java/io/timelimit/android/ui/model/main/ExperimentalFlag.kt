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

import io.timelimit.android.R
import io.timelimit.android.data.Database
import io.timelimit.android.data.model.ExperimentalFlags
import io.timelimit.android.integration.platform.android.foregroundapp.LollipopForegroundAppHelper

data class DiagnoseExperimentalFlagItem(
    val label: Int,
    val enableFlags: Long,
    val disableFlags: Long,
    val enable: (flags: Long) -> Boolean,
    val postEnableHook: ((Database) -> Unit)? = null,
    val config: Boolean = false
) {
    companion object {
        val items = listOf(
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_slb,
                enableFlags = ExperimentalFlags.SYSTEM_LEVEL_BLOCKING,
                disableFlags = ExperimentalFlags.SYSTEM_LEVEL_BLOCKING,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_nas,
                enableFlags = ExperimentalFlags.NETWORKTIME_AT_SYSTEMLEVEL,
                disableFlags = ExperimentalFlags.NETWORKTIME_AT_SYSTEMLEVEL,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_isc,
                enableFlags = ExperimentalFlags.IGNORE_SYSTEM_CONNECTION_STATUS,
                disableFlags = ExperimentalFlags.IGNORE_SYSTEM_CONNECTION_STATUS,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_chs,
                enableFlags = ExperimentalFlags.CUSTOM_HOME_SCREEN,
                disableFlags = ExperimentalFlags.CUSTOM_HOME_SCREEN or ExperimentalFlags.CUSTOM_HOMESCREEN_DELAY,
                enable = { true },
                postEnableHook = { database -> database.config().setDefaultHomescreenSync(null) }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_chd,
                enableFlags = ExperimentalFlags.CUSTOM_HOMESCREEN_DELAY,
                disableFlags = ExperimentalFlags.CUSTOM_HOMESCREEN_DELAY,
                enable = { flags -> flags and ExperimentalFlags.CUSTOM_HOME_SCREEN == ExperimentalFlags.CUSTOM_HOME_SCREEN },
                config = true
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_mld,
                enableFlags = ExperimentalFlags.HIGH_MAIN_LOOP_DELAY,
                disableFlags = ExperimentalFlags.HIGH_MAIN_LOOP_DELAY,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_kcs,
                enableFlags = ExperimentalFlags.KEEP_CONNECTED_WHEN_SCREEN_OFF,
                disableFlags = ExperimentalFlags.KEEP_CONNECTED_WHEN_SCREEN_OFF,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_mad,
                enableFlags = ExperimentalFlags.MULTI_APP_DETECTION,
                disableFlags = ExperimentalFlags.MULTI_APP_DETECTION,
                enable = { LollipopForegroundAppHelper.enableMultiAppDetectionGeneral }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_rsl,
                enableFlags = ExperimentalFlags.REQUIRE_SYNC_FOR_PARENT_LOGIN,
                disableFlags = ExperimentalFlags.REQUIRE_SYNC_FOR_PARENT_LOGIN,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_hmw,
                enableFlags = ExperimentalFlags.HIDE_MANIPULATION_WARNING,
                disableFlags = ExperimentalFlags.HIDE_MANIPULATION_WARNING,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_esb,
                enableFlags = ExperimentalFlags.ENABLE_SOFT_BLOCKING,
                disableFlags = ExperimentalFlags.ENABLE_SOFT_BLOCKING,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_srn,
                enableFlags = ExperimentalFlags.SYNC_RELATED_NOTIFICATIONS,
                disableFlags = ExperimentalFlags.SYNC_RELATED_NOTIFICATIONS,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_soc,
                enableFlags = ExperimentalFlags.STRICT_OVERLAY_CHECKING,
                disableFlags = ExperimentalFlags.STRICT_OVERLAY_CHECKING,
                enable = { true }
            ),
            DiagnoseExperimentalFlagItem(
                label = R.string.diagnose_exf_pac,
                enableFlags = ExperimentalFlags.PERMIT_ALLOWLIST_COUNTING,
                disableFlags = ExperimentalFlags.PERMIT_ALLOWLIST_COUNTING,
                enable = { true }
            ),
        )
    }
}