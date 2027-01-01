package com.github.ljarka.radarek.core.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.github.ljarka.radarek.core.database.RadarekDatabase
import com.github.ljarka.radarek.core.model.FlightSearchRepository
import com.github.ljarka.radarek.core.model.FlightSourceAdapter
import com.github.ljarka.radarek.core.sources.DeepLinkAdapter
import com.github.ljarka.radarek.core.sources.FakeFlightSourceAdapter
import com.github.ljarka.radarek.core.sources.HttpRemoteScraperClient
import com.github.ljarka.radarek.core.sources.HttpStayClient
import com.github.ljarka.radarek.core.sources.NbpExchangeRates
import com.github.ljarka.radarek.core.sources.PoliteHttpClient
import com.github.ljarka.radarek.core.sources.RemoteScraperClient
import com.github.ljarka.radarek.core.sources.RyanairAdapter
import com.github.ljarka.radarek.core.sources.ServerHttp
import com.github.ljarka.radarek.core.sources.StayClient
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.time.Clock
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient

/** Work that must finish even when the screen that started it is gone. */
@Qualifier
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object DataModule {
    @Provides
    fun clock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun dataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }

    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): RadarekDatabase =
        Room.databaseBuilder(context, RadarekDatabase::class.java, RadarekDatabase.NAME).build()

    @Provides
    fun priceHistory(database: RadarekDatabase) = database.priceHistory()

    @Provides
    fun savedOffers(database: RadarekDatabase) = database.savedOffers()

    @Provides
    fun watchRules(database: RadarekDatabase) = database.watchRules()

    @Provides
    fun alertLog(database: RadarekDatabase) = database.alertLog()

    @Provides
    fun sourceRuns(database: RadarekDatabase) = database.sourceRuns()

    @Provides
    fun ideas(database: RadarekDatabase) = database.ideas()

    @Provides
    @Singleton
    fun okHttp(): OkHttpClient = OkHttpClient()

    /** Every source of the app. A new airline is added here (docs/SOURCES.md). */
    @Provides
    @Singleton
    fun adapters(client: OkHttpClient, clock: Clock): List<@JvmSuppressWildcards FlightSourceAdapter> =
        listOf(ryanair(client, clock)) + DeepLinkAdapter.all() + FakeFlightSourceAdapter(clock)

    private fun ryanair(client: OkHttpClient, clock: Clock) =
        RyanairAdapter(PoliteHttpClient(client), clock, NbpExchangeRates(PoliteHttpClient(client), clock))

    @Provides
    @Singleton
    fun serverHttp(client: OkHttpClient) = ServerHttp(client)

    @Provides
    fun remoteScraper(http: ServerHttp): RemoteScraperClient = HttpRemoteScraperClient(http)

    @Provides
    fun stayClient(http: ServerHttp): StayClient = HttpStayClient(http)
}

@Module
@InstallIn(SingletonComponent::class)
interface DataBindings {
    @Binds
    fun searchRepository(implementation: SwitchingSearchRepository): FlightSearchRepository

    @Binds
    fun connectivity(implementation: AndroidConnectivity): Connectivity

    @Binds
    fun alertNotifier(implementation: AlertNotifications): AlertNotifier

    @Binds
    fun stayNotifier(implementation: StayNotifications): StayNotifier
}
