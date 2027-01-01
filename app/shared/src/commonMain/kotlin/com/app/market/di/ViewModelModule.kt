package com.app.market.di

import com.app.market.viewmodel.AppDetailViewModel
import com.app.market.viewmodel.CategoryViewModel
import com.app.market.viewmodel.DeviceProfileViewModel
import com.app.market.viewmodel.DownloadingAppsViewModel
import com.app.market.viewmodel.HistoricalVersionsViewModel
import com.app.market.viewmodel.IgnoredAppsViewModel
import com.app.market.viewmodel.InstallerSettingsViewModel
import com.app.market.viewmodel.SavedPackagesViewModel
import com.app.market.viewmodel.SearchViewModel
import com.app.market.viewmodel.ThemeSettingsViewModel
import com.app.market.viewmodel.TodayViewModel
import com.app.market.viewmodel.UpdateHistoryViewModel
import com.app.market.viewmodel.InstallHistoryViewModel
import com.app.market.viewmodel.UpdatesViewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module
import org.koin.core.module.dsl.viewModel
import org.koin.core.qualifier.named
import com.app.market.domain.model.market.AppSource

val viewModelModule = module {
    viewModelOf(::UpdatesViewModel)
    viewModelOf(::ThemeSettingsViewModel)
    viewModelOf(::UpdateHistoryViewModel)
    viewModelOf(::InstallHistoryViewModel)
    viewModelOf(::SearchViewModel)
    viewModelOf(::SavedPackagesViewModel)
    viewModelOf(::DownloadingAppsViewModel)
    viewModelOf(::InstallerSettingsViewModel)
    viewModelOf(::IgnoredAppsViewModel)
    viewModel {
        HistoricalVersionsViewModel(get(), get(), get(), get(), mapOf(
            AppSource.FDROID to get(), AppSource.IZZYONDROID to get(named("izzy")),
        ))
    }
    viewModelOf(::DeviceProfileViewModel)
    viewModelOf(::AppDetailViewModel)
    viewModelOf(::TodayViewModel)
    viewModelOf(::CategoryViewModel)
}
