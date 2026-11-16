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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.Card
import androidx.compose.material.LinearProgressIndicator
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.paging.PagingData
import androidx.paging.compose.collectAsLazyPagingItems
import io.timelimit.android.R
import io.timelimit.android.data.model.PendingSyncAction
import io.timelimit.android.ui.diagnose.exception.DiagnoseExceptionDialog
import io.timelimit.android.ui.diagnose.exception.ErrorDialog
import kotlinx.coroutines.flow.Flow
import org.json.JSONObject

@Composable
fun DiagnoseSyncScreen(
    content: DiagnoseSyncScreenContent,
    paddingValues: PaddingValues,
    modifier: Modifier = Modifier
) {
    val lazyItems = content.list.collectAsLazyPagingItems()

    val empty = lazyItems.loadState.isIdle && lazyItems.itemCount == 0
    val working = content.busy

    if (empty) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Text(
                stringResource(R.string.diagnose_sync_empty),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(16.dp).align(Alignment.CenterStart)
            )

            if (working) LinearProgressIndicator(
                Modifier.fillMaxWidth()
            )
        }
    } else {
        Box(modifier) {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = object: PaddingValues {
                    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateLeftPadding(layoutDirection) + 8.dp
                    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateRightPadding(layoutDirection) + 8.dp
                    override fun calculateTopPadding(): Dp = paddingValues.calculateTopPadding() + 8.dp
                    override fun calculateBottomPadding(): Dp = paddingValues.calculateBottomPadding() + 8.dp
                }
            ) {
                items (lazyItems.itemCount) { index ->
                    lazyItems[index].let { item ->
                        val text = if (item == null) {
                            "null"
                        } else {
                            val builder = StringBuilder("sequence number: ${item.sequenceNumber}\n")

                            if (item.userId.isNotEmpty()) {
                                builder.append("user: ${item.userId}\n")
                            }

                            if (item.integrity.isNotEmpty()) {
                                builder.append("integrity: ${item.integrity}\n")
                            }

                            builder.append("action: ").append(
                                try {
                                    JSONObject(item.encodedAction).toString(2)
                                } catch (ex: Exception) {
                                    "error"
                                }
                            )

                            builder.toString()
                        }

                        Card (Modifier.fillMaxWidth()) {
                            Text(
                                text,
                                Modifier.padding(8.dp)
                            )
                        }
                    }
                }
            }

            if (working) LinearProgressIndicator(
                Modifier.fillMaxWidth().padding(object: PaddingValues {
                    override fun calculateLeftPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateLeftPadding(layoutDirection)
                    override fun calculateRightPadding(layoutDirection: LayoutDirection): Dp = paddingValues.calculateRightPadding(layoutDirection)
                    override fun calculateTopPadding(): Dp = paddingValues.calculateTopPadding()
                    override fun calculateBottomPadding(): Dp = 0.dp
                })
            )
        }
    }

    content.dialog?.let { DiagnoseExceptionDialog(it) }
}

data class DiagnoseSyncScreenContent(
    val list: Flow<PagingData<PendingSyncAction>>,
    val busy: Boolean,
    val dialog: ErrorDialog?,
    val clearCache: () -> Unit,
    val requestSync: () -> Unit,
    val showException: (() -> Unit)?,
)