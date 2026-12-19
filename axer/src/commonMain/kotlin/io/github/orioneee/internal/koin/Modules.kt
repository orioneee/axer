package io.github.orioneee.internal.koin

import io.github.orioneee.internal.AxerDataProvider
import io.github.orioneee.internal.presentation.screens.database.TableDetailsViewModel
import io.github.orioneee.internal.presentation.screens.database.allQueries.AllQueriesViewModel
import io.github.orioneee.internal.presentation.screens.database.rawQuery.RawQueryViewModel
import io.github.orioneee.internal.presentation.screens.database.tableList.ListDatabaseViewModel
import io.github.orioneee.internal.presentation.screens.exceptions.list.ExceptionListViewModel
import io.github.orioneee.internal.presentation.screens.exceptions.details.ExceptionDetailsViewModel
import io.github.orioneee.internal.presentation.screens.logView.LogViewViewModel
import io.github.orioneee.internal.presentation.screens.requests.details.RequestDetailsViewModel
import io.github.orioneee.internal.presentation.screens.requests.list.RequestListViewModel
import io.github.orioneee.internal.presentation.screens.requests.mock.MockRuleViewModel
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

internal object Modules {
    fun getModules() = listOf(
        getPlatformModules(),
        storageModule,
        viewModelModule,
    )

    private val viewModelModule = module {
        viewModel { (provider: AxerDataProvider) ->
            RequestListViewModel(
                dataProvider = provider
            )
        }
        viewModel { (provider: AxerDataProvider, requestId: Long) ->
            RequestDetailsViewModel(
                dataProvider = provider,
                requestId = requestId
            )
        }
        // By position: the rule and the request are both optional.
        viewModel { parameters ->
            MockRuleViewModel(parameters[0], parameters[1], parameters[2])
        }
        viewModel { (provider: AxerDataProvider) ->
            ExceptionListViewModel(provider)
        }
        viewModel { (provider: AxerDataProvider, exceptionID: Long?) ->
            ExceptionDetailsViewModel(provider, exceptionID)
        }
        viewModel { (provider: AxerDataProvider, file: String, tableName: String) ->
            TableDetailsViewModel(provider, file, tableName)
        }
        viewModel { (provider: AxerDataProvider, file: String) ->
            RawQueryViewModel(provider, file)
        }
        viewModel { (provider: AxerDataProvider) ->
            AllQueriesViewModel(provider)
        }
        viewModel { (provider: AxerDataProvider) ->
            LogViewViewModel(provider)
        }
        viewModel { (provider: AxerDataProvider) ->
            ListDatabaseViewModel(
                dataProvider = provider
            )
        }
    }
}

internal expect fun getPlatformModules(): Module

/** The DAOs over the on-device database; empty on web. */
internal expect val storageModule: Module
