package com.danielitocode.facturador

import android.app.Application
import com.danielitocode.facturador.di.appModule
import com.danielitocode.facturador.features.auth.di.authModule
import com.danielitocode.facturador.features.catalog.di.catalogModule
import com.danielitocode.facturador.features.consumables.consumablesModule
import com.danielitocode.facturador.features.exchange.di.exchangeModule
import com.danielitocode.facturador.features.finance.di.financeModule
import com.danielitocode.facturador.features.projects.di.projectsModule
import com.danielitocode.facturador.features.reservations.di.reservationsModule
import org.koin.android.ext.koin.androidContext
import org.koin.android.ext.koin.androidLogger
import org.koin.core.context.startKoin
import org.koin.core.logger.Level

class FacturadorApp : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidLogger(Level.ERROR)
            androidContext(this@FacturadorApp)
            modules(
                appModule,
                authModule,
                reservationsModule,
                financeModule,
                catalogModule,
                consumablesModule,
                projectsModule,
                exchangeModule
            )
        }
    }
}
