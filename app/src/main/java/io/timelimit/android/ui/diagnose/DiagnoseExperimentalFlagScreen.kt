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

import android.widget.NumberPicker
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.AlertDialog
import androidx.compose.material.Checkbox
import androidx.compose.material.Icon
import androidx.compose.material.IconButton
import androidx.compose.material.Text
import androidx.compose.material.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import io.timelimit.android.R

@Composable
fun DiagnoseExperimentalFlagScreen(content: DiagnoseExperimentalFlagScreenContent, paddingValues: PaddingValues, modifier: Modifier = Modifier) {
    LazyColumn(
        verticalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = object: PaddingValues {
            override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateLeftPadding(layoutDirection) + 8.dp
            override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateRightPadding(layoutDirection) + 8.dp
            override fun calculateTopPadding(): Dp = paddingValues.calculateTopPadding() + 8.dp
            override fun calculateBottomPadding(): Dp = paddingValues.calculateBottomPadding() + 8.dp
        },
        modifier = modifier
    ) {
        items(content.items, key={ it.label }) { item ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .let {
                        if (item.check != null) it.clickable(onClick = {
                            item.check(!item.checked)
                        })
                        else it
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                Checkbox(
                    checked = item.checked,
                    onCheckedChange = item.check ?: {/* dummy to avoid different padding when not clickable */},
                    enabled = item.check != null
                )

                Spacer(Modifier.width(8.dp))

                Text(
                    stringResource(item.label),
                    Modifier.weight(1f)
                )

                item.settings?.let { settingsHook ->
                    IconButton(
                        settingsHook,
                        enabled = item.check != null
                    ) {
                        Icon(
                            Icons.Default.Settings,
                            contentDescription = stringResource(R.string.diagnose_exf_ms)
                        )
                    }
                }
            }
        }
    }

    content.dialog?.let { dialog ->
        AlertDialog(
            onDismissRequest = dialog.cancel,
            title = { Text(stringResource(dialog.title)) },
            text = {
                Column {
                    Text(stringResource(dialog.description))

                    AndroidView(
                        factory = { context -> NumberPicker(context) },
                        modifier = Modifier.fillMaxWidth().clipToBounds(),
                        update = { picker ->
                            picker.setOnValueChangedListener(null)

                            picker.minValue = dialog.min
                            picker.maxValue = dialog.max
                            picker.value = dialog.value

                            picker.setOnValueChangedListener { _, _, newValue ->
                                dialog.modify(newValue)
                            }
                        }
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = dialog.save) {
                    Text(stringResource(R.string.generic_save))
                }
            }
        )
    }
}

data class DiagnoseExperimentalFlagScreenContent(
    val items: List<Item>,
    val dialog: SliderDialog?
) {
    data class Item(
        val label: Int,
        val checked: Boolean,
        val check: ((Boolean) -> Unit)?,
        val settings: (() -> Unit)?,
    )

    data class SliderDialog(
        val title: Int,
        val description: Int,
        val value: Int,
        val min: Int,
        val max: Int,
        val modify: (Int) -> Unit,
        val cancel: () -> Unit,
        val save: () -> Unit
    )
}