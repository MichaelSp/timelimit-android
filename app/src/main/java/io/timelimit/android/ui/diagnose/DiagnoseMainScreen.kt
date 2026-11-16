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

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.timelimit.android.R
import io.timelimit.android.ui.diagnose.exception.DiagnoseExceptionDialog
import io.timelimit.android.ui.diagnose.exception.ErrorDialog

@Composable
fun DiagnoseMainScreen(
    content: DiagnoseMainScreenContent,
    paddingValues: PaddingValues,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(paddingValues)
            .padding(8.dp)
    ) {
        OutlinedButton(content.systemClock, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_clock_title))
        }

        OutlinedButton(content.connectionStatus, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_connection_title))
        }

        OutlinedButton(content.synchronisation, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_sync_title))
        }

        OutlinedButton(content.cryptography, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_cry_title))
        }

        OutlinedButton(content.battery, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_bat_title))
        }

        OutlinedButton(content.experimentalFlags, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_exf_title))
        }

        OutlinedButton(
            content.backgroundTaskException ?: {},
            enabled = content.backgroundTaskException != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(stringResource(R.string.diagnose_bg_task_loop_ex))
        }

        OutlinedButton(content.exitReasons, Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.diagnose_er_title))
        }
    }

    content.dialog?.let { DiagnoseExceptionDialog(it) }
}

data class DiagnoseMainScreenContent(
    val systemClock: () -> Unit,
    val connectionStatus: () -> Unit,
    val synchronisation: () -> Unit,
    val cryptography: () -> Unit,
    val battery: () -> Unit,
    val experimentalFlags: () -> Unit,
    val backgroundTaskException: (() -> Unit)?,
    val exitReasons: () -> Unit,
    val dialog: ErrorDialog?
)