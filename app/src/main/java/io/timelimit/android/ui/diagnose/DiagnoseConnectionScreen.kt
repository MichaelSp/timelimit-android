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
package io.timelimit.android.ui.diagnose

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Card
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.timelimit.android.R
import io.timelimit.android.integration.platform.NetworkId
import io.timelimit.android.sync.websocket.networkstatus.NetworkStatus
import io.timelimit.android.ui.ThemeRes
import io.timelimit.android.ui.diagnose.exception.DiagnoseExceptionDialog
import io.timelimit.android.ui.diagnose.exception.ErrorDialog

@Composable
fun DiagnoseConnectionScreen(content: DiagnoseConnectionScreenContent, modifier: Modifier) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Text(
                    stringResource(R.string.diagnose_connection_title),
                    style = ThemeRes.cardTitle
                )

                Text(stringResource(
                    R.string.diagnose_connection_general,
                    stringResource(when (content.systemStatus) {
                        NetworkStatus.Online -> R.string.diagnose_connection_yes
                        NetworkStatus.Offline -> R.string.diagnose_connection_no
                    })
                ))

                Text(stringResource(
                    R.string.diagnose_connection_own_server,
                    stringResource(
                        if (content.isWebsocketConnected) R.string.diagnose_connection_yes
                        else R.string.diagnose_connection_no
                    )
                ))

                OutlinedButton(
                    onClick = when (val r = content.testRequest) {
                        is DiagnoseConnectionScreenContent.TestRequest.Ready -> r.start
                        else -> ({ /* do nothing */ })
                    },
                    enabled = content.testRequest is DiagnoseConnectionScreenContent.TestRequest.Ready,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.diagnose_connection_check_button))
                }
            }
        }

        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Text(
                    stringResource(R.string.diagnose_connection_network_id),
                    style = ThemeRes.cardTitle
                )

                Text(when (val networkId = content.networkId) {
                    NetworkId.MissingPermission -> "missing permission"
                    NetworkId.NoNetworkConnected -> "no network connected"
                    is NetworkId.Network -> networkId.id
                })
            }
        }
    }

    content.errorDialog?.let { DiagnoseExceptionDialog(it) }
}

class DiagnoseConnectionScreenContent(
    val systemStatus: NetworkStatus,
    val isWebsocketConnected: Boolean,
    val testRequest: TestRequest,
    val networkId: NetworkId,
    val errorDialog: ErrorDialog?
) {
    sealed class TestRequest {
        object Running: TestRequest()
        class Ready(val start: () -> Unit): TestRequest()
    }
}