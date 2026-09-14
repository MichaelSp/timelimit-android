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

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.Card
import androidx.compose.material.OutlinedButton
import androidx.compose.material.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.timelimit.android.R
import io.timelimit.android.date.CalendarCache
import io.timelimit.android.date.DateInTimezone
import io.timelimit.android.date.getMinuteOfWeek
import io.timelimit.android.ui.ThemeRes
import io.timelimit.android.util.TimeTextUtil
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@Composable
fun DiagnoseClockScreen(content: DiagnoseClockScreenContent, modifier: Modifier) {
    val context = LocalContext.current

    val dateInTmezone = remember(content.timeZone, content.timestamp) {
        DateInTimezone.newInstance(content.timestamp, content.timeZone)
    }
    val minuteOfWeek = remember(content.timeZone, content.timestamp) {
        getMinuteOfWeek(content.timestamp, content.timeZone)
    }
    val epochalSecond = remember(content.timestamp) { content.timestamp / 1000 }
    val timeZoneName = remember(content.timeZone) { content.timeZone.displayName }
    val timeOfDay = remember(content.timeZone, content.timestamp) {
        val calendar = CalendarCache.getCalendar()

        calendar.firstDayOfWeek = Calendar.MONDAY

        calendar.timeZone = content.timeZone
        calendar.timeInMillis = content.timestamp

        String.format(Locale.ENGLISH, "%2d:%02d", calendar.get(Calendar.HOUR_OF_DAY), calendar.get(Calendar.MINUTE))
    }
    val dateString = remember(content.timeZone, content.timestamp, context) {
        DateFormat.getDateFormat(context).apply {
            setTimeZone(content.timeZone)
        }.format(Date(content.timestamp))
    }

    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(8.dp)
    ) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(8.dp)) {
                Text(
                    stringResource(R.string.diagnose_clock_title),
                    style = ThemeRes.cardTitle
                )

                Text(stringResource(R.string.diagnose_clock_epoch_seconds, epochalSecond))
                Text(stringResource(R.string.diagnose_clock_timezone, timeZoneName))
                Text(stringResource(R.string.diagnose_clock_time_of_day, timeOfDay))
                Text(stringResource(R.string.diagnose_clock_date, dateString))
                Text(stringResource(R.string.diagnose_clock_day_of_week, dateInTmezone.dayOfWeek))
                Text(stringResource(R.string.diagnose_clock_day_of_epoch, dateInTmezone.dayOfEpoch))
                Text(stringResource(R.string.diagnose_clock_minute_of_week, minuteOfWeek))

                Text(stringResource(
                    R.string.diagnose_clock_last_time_request,
                    if (content.networkTime == null) stringResource(R.string.diagnose_clock_last_time_request_disabled)
                    else if (content.networkTime.durationSinceLastSuccessfullySync == null) stringResource(R.string.diagnose_clock_last_time_request_never)
                    else stringResource(
                        R.string.diagnose_clock_last_time_request_x_ago,
                        TimeTextUtil.minutes((content.networkTime.durationSinceLastSuccessfullySync / (1000 * 60)).toInt(), context)
                    )
                ))

                OutlinedButton(
                    onClick = content.networkTime?.requestSync ?: {},
                    enabled = content.networkTime?.requestSync != null,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(stringResource(R.string.diagnose_clock_btn_sync))
                }
            }
        }
    }
}

class DiagnoseClockScreenContent (
    val timeZone: TimeZone,
    val timestamp: Long,
    val networkTime: NetworkTime?
) {
    class NetworkTime (
        val durationSinceLastSuccessfullySync: Long?,
        val requestSync: () -> Unit
    )
}