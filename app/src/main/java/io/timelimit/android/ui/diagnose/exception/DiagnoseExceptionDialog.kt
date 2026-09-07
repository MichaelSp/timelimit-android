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
package io.timelimit.android.ui.diagnose.exception

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.AlertDialog
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.AlignmentLine
import androidx.compose.ui.layout.FirstBaseline
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.timelimit.android.R
import io.timelimit.android.util.Clipboard

@Composable
fun DiagnoseExceptionDialog(dialog: ErrorDialog) {
    DiagnoseExceptionDialog(
        message = dialog.message,
        close = dialog.close
    )
}

@Composable
fun DiagnoseExceptionDialog(message: String, close: () -> Unit) {
    val context = LocalContext.current

    AlertDialog(
        onDismissRequest = close,
        text = {
            Layout(
                content = {
                    Text(message, Modifier.verticalScroll(rememberScrollState()))
                },
                measurePolicy = { measurables, constraints ->
                    val measurable = measurables.single()
                    val placeable = measurable.measure(constraints)

                    layout(
                        width = placeable.width,
                        height = placeable.height,
                        alignmentLines = mapOf(
                            FirstBaseline to AlignmentLine.Unspecified
                        )
                    ) {
                        placeable.place(0, 0)
                    }
                }
            )
        },
        confirmButton = {
            TextButton(onClick = close) {
                Text(stringResource(R.string.generic_ok))
            }
        },
        dismissButton = {
            TextButton(onClick = {
                Clipboard.setAndToast(context, message)
            }) {
                Text(stringResource(R.string.diagnose_sync_copy_to_clipboard))
            }
        }
    )
}

data class ErrorDialog(val message: String, val close: () -> Unit)