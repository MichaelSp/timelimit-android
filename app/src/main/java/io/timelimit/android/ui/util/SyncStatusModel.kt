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
package io.timelimit.android.ui.util

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.asLiveData
import androidx.lifecycle.map
import androidx.lifecycle.switchMap
import io.timelimit.android.R
import io.timelimit.android.livedata.liveDataFromNullableValue
import io.timelimit.android.logic.DefaultAppLogic
import io.timelimit.android.sync.SyncUtil

class SyncStatusModel(application: Application): AndroidViewModel(application) {
    private val logic = DefaultAppLogic.with(application)
    private val db = logic.database
    private val sync = logic.syncUtil

    private val isConnectedMode = db.config().getDeviceAuthTokenAsync().map { it.isNotEmpty() }
    private val isConnected = logic.isConnected
    private val hasQueuedItems = db.pendingSyncAction().countAllActionsLive().map { it != 0L }

    val statusText = isConnectedMode.switchMap { connectedMode ->
        if (connectedMode) {
            isConnected.switchMap { connected ->
                if (connected) {
                    val baseShort = application.getString(R.string.sync_status_online_short)
                    val baseLong = application.getString(R.string.sync_status_online_long)

                    sync.syncRequest.asLiveData().map { request ->
                        when (request) {
                            SyncUtil.SyncRequest.Priority.ImportantEnqueueForOffline,
                            SyncUtil.SyncRequest.Priority.Important,
                            SyncUtil.SyncRequest.Priority.Unimportant ->  application.getString(R.string.sync_status_not_synced, baseShort)
                            SyncUtil.SyncRequest.Priority.VeryUnimportant -> application.getString(R.string.sync_status_unimportant_not_synced, baseShort)
                            null -> baseLong
                        }
                    }
                } else {
                    val base = application.getString(R.string.sync_status_offline)

                    hasQueuedItems.map { itemsPending ->
                        if (itemsPending) {
                            application.getString(R.string.sync_status_not_synced, base)
                        } else {
                            base
                        }
                    }
                }
            }
        } else {
            liveDataFromNullableValue(null as String?)
        }
    }

    fun handleStart() { logic.networkStatus.forceRefresh() }
}