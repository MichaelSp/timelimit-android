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
import io.timelimit.android.data.model.CryptContainerMetadata
import io.timelimit.android.R
import kotlinx.coroutines.flow.Flow

@Composable
fun DiagnoseCryptoScreen(
    content: Flow<PagingData<CryptContainerMetadata>>,
    paddingValues: PaddingValues,
    modifier: Modifier = Modifier
) {
    val lazyItems = content.collectAsLazyPagingItems()

    if (lazyItems.loadState.isIdle && lazyItems.itemCount == 0) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .padding(16.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            Text(
                stringResource(R.string.diagnose_sync_empty),
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
            )
        }
    } else {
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
            items (lazyItems.itemCount) { index ->
                lazyItems[index].let { item ->
                    val text = if (item == null) "null"
                    else StringBuilder().also { builder ->
                        builder.append("container id: ").append(item.cryptContainerId).append('\n')
                        builder.append("device id: ").append(item.deviceId ?: "null").append('\n')
                        builder.append("category id: ").append(item.categoryId ?: "null").append('\n')
                        builder.append("type: ").append(item.type).append('\n')
                        builder.append("current generation: ").append(item.currentGeneration).append('\n')
                        builder.append("next counter: ").append(item.nextCounter).append('\n')
                        builder.append("server version: ").append(item.serverVersion).append('\n')
                        builder.append("status: ").append(
                            when (item.status) {
                                CryptContainerMetadata.ProcessingStatus.MissingKey -> "missing key"
                                CryptContainerMetadata.ProcessingStatus.DowngradeDetected -> "downgrade"
                                CryptContainerMetadata.ProcessingStatus.Unprocessed -> "unprocessed"
                                CryptContainerMetadata.ProcessingStatus.CryptoDamage -> "crypto damage"
                                CryptContainerMetadata.ProcessingStatus.ContentDamage -> "content damaged"
                                CryptContainerMetadata.ProcessingStatus.Finished -> "finished"
                            }
                        ).append('\n')
                    }.toString()

                    Card (Modifier.fillMaxWidth()) {
                        Text(
                            text,
                            Modifier.padding(8.dp)
                        )
                    }
                }
            }
        }
    }
}