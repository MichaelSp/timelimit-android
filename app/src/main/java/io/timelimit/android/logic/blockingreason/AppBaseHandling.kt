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

package io.timelimit.android.logic.blockingreason

import io.timelimit.android.BuildConfig
import io.timelimit.android.data.extensions.getCategoryWithParentCategories
import io.timelimit.android.data.model.ExperimentalFlags
import io.timelimit.android.data.model.derived.CategoryRelatedData
import io.timelimit.android.data.model.derived.DeviceRelatedData
import io.timelimit.android.data.model.derived.UserRelatedData
import io.timelimit.android.integration.platform.android.AndroidIntegrationApps
import io.timelimit.android.logic.BlockingLevel
import io.timelimit.android.logic.DummyApps

sealed class AppBaseHandling {
    abstract val level: BlockingLevel
    abstract val needsNetworkId: Boolean
    abstract fun getCategories(purpose: GetCategoriesPurpose): Iterable<String>

    object Idle: AppBaseHandling() {
        override val level = BlockingLevel.App
        override val needsNetworkId = false
        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = emptyList()
    }

    object PauseLogic: AppBaseHandling() {
        override val level = BlockingLevel.App
        override val needsNetworkId = false
        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = emptyList()
    }

    class Allowlist(override val level: BlockingLevel): AppBaseHandling() {
        override val needsNetworkId = false
        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = emptyList()
    }

    object TemporarilyAllowed: AppBaseHandling() {
        override val level = BlockingLevel.App
        override val needsNetworkId = false
        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = emptyList()
    }

    object BlockDueToNoCategory: AppBaseHandling() {
        override val level = BlockingLevel.App
        override val needsNetworkId = false
        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = emptyList()
    }

    data class SanctionCountEverything(val categoryIds: Set<String>): AppBaseHandling() {
        override val level = BlockingLevel.App
        override val needsNetworkId = false

        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = when (purpose) {
            GetCategoriesPurpose.ShowingInStatusNotification -> emptyList()
            GetCategoriesPurpose.DelayedSessionDurationCounting -> categoryIds
            GetCategoriesPurpose.UsageCounting -> categoryIds
            GetCategoriesPurpose.Blocking -> emptyList()
        }
    }

    data class UseCategories(
        val categoryIds: Set<String>,
        val shouldCount: Boolean,
        val shouldBlock: Boolean,
        override val level: BlockingLevel,
        override val needsNetworkId: Boolean
    ): AppBaseHandling() {
        init {
            if (categoryIds.isEmpty()) {
                throw IllegalStateException()
            }
        }

        override fun getCategories(purpose: GetCategoriesPurpose): Iterable<String> = when (purpose) {
            GetCategoriesPurpose.ShowingInStatusNotification -> categoryIds
            GetCategoriesPurpose.DelayedSessionDurationCounting -> categoryIds
            GetCategoriesPurpose.UsageCounting -> if (shouldCount) categoryIds else emptyList()
            GetCategoriesPurpose.Blocking -> if (shouldBlock) categoryIds else emptyList()
        }
    }

    companion object {
        fun calculate(
                foregroundAppPackageName: String?,
                foregroundAppActivityName: String?,
                pauseForegroundAppBackgroundLoop: Boolean,
                pauseCounting: Boolean,
                userRelatedData: UserRelatedData,
                deviceRelatedData: DeviceRelatedData,
                isSystemImageApp: Boolean
        ): AppBaseHandling =
            if (pauseForegroundAppBackgroundLoop) {
                PauseLogic
            } else if (foregroundAppPackageName == null) {
                Idle
            } else {
                fun permitAllowListTimeCounting() =
                    deviceRelatedData.isExperimentalFlagSetSync(
                        ExperimentalFlags.PERMIT_ALLOWLIST_COUNTING
                    )

                val allowListLevel = if (foregroundAppPackageName == BuildConfig.APPLICATION_ID) BlockingLevel.App
                else if (isSystemImageApp) {
                    if (
                        AndroidIntegrationApps.ignoredApps[foregroundAppPackageName] == AndroidIntegrationApps.IgnoredAppHandling.Ignore
                    ) BlockingLevel.App
                    else if (
                        foregroundAppActivityName != null && AndroidIntegrationApps.shouldIgnoreActivity(foregroundAppPackageName, foregroundAppActivityName)
                    ) BlockingLevel.Activity
                    else null
                } else null

                if (allowListLevel != null && !permitAllowListTimeCounting()) Allowlist(allowListLevel)
                else if (deviceRelatedData.temporarilyAllowedApps.contains(foregroundAppPackageName)) TemporarilyAllowed
                else {
                    val startCategoryIdAndLevel = run {
                        val tryActivityLevelBlocking = deviceRelatedData.deviceEntry.enableActivityLevelBlocking && foregroundAppActivityName != null

                        val appLevelCategoryItem = userRelatedData.findCategoryAppTryDeviceSpecificFirst(
                            packageName = foregroundAppPackageName,
                            activityName = null,
                            deviceId = deviceRelatedData.deviceEntry.id
                        ) ?: run {
                            if (isSystemImageApp) userRelatedData.findCategoryAppTryDeviceSpecificFirst(
                                packageName = DummyApps.NOT_ASSIGNED_SYSTEM_IMAGE_APP,
                                activityName = null,
                                deviceId = deviceRelatedData.deviceEntry.id
                            ) else null
                        }

                        // use a function to only calculate when needed (Kotlin does not have lazy evaluation)
                        fun appLevelCategoryIdWithLevel(): Pair<String, BlockingLevel>? = appLevelCategoryItem?.let {
                            Pair(it.categoryId, BlockingLevel.App)
                        }

                        if (tryActivityLevelBlocking) {
                            val activityLevelCategoryItem = userRelatedData.findCategoryAppTryDeviceSpecificFirst(
                                packageName = foregroundAppPackageName,
                                activityName = foregroundAppActivityName,
                                deviceId = deviceRelatedData.deviceEntry.id
                            )

                            val appLevelCategoryMoreImportant = appLevelCategoryItem != null && activityLevelCategoryItem != null &&
                                    appLevelCategoryItem.appSpecifier.deviceId != null &&
                                    activityLevelCategoryItem.appSpecifier.deviceId == null

                            if (activityLevelCategoryItem == null || appLevelCategoryMoreImportant)
                                appLevelCategoryIdWithLevel()
                            else
                                Pair(activityLevelCategoryItem.categoryId, BlockingLevel.Activity)
                        } else appLevelCategoryIdWithLevel()
                    }

                    val startCategoryAndLevel: Pair<CategoryRelatedData, BlockingLevel>? = startCategoryIdAndLevel?.let { (categoryId, level) ->
                        userRelatedData.categoryById[categoryId]?.let { category ->
                            Pair(category, level)
                        }
                    } ?: userRelatedData.categoryById[userRelatedData.user.categoryForNotAssignedApps]?.let { category ->
                        Pair(category, BlockingLevel.App)
                    }

                    if (startCategoryAndLevel == null) {
                        if (allowListLevel == null) BlockDueToNoCategory
                        else Allowlist(allowListLevel)
                    } else {
                        val (startCategory, level) = startCategoryAndLevel

                        val categoryIds = userRelatedData.getCategoryWithParentCategories(startCategoryId = startCategory.category.id)

                        UseCategories(
                            categoryIds = categoryIds,
                            shouldCount = !pauseCounting,
                            shouldBlock = allowListLevel == null,
                            level = level,
                            needsNetworkId = categoryIds.find { categoryId ->
                                userRelatedData.categoryById[categoryId]!!.networks.isNotEmpty()
                            } != null
                        )
                    }
                }
            }

        fun getCategories(items: List<AppBaseHandling>, purpose: GetCategoriesPurpose): Set<String> {
            val result = mutableSetOf<String>()

            items.forEach { item ->
                result.addAll(item.getCategories(purpose))
            }

            return result
        }
    }

    enum class GetCategoriesPurpose {
        ShowingInStatusNotification,
        DelayedSessionDurationCounting,
        UsageCounting,
        Blocking
    }
}