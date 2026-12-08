package dev.glasscast.app

import android.app.Application
import dev.glasscast.app.core.AppRepository
import dev.glasscast.app.core.ClipboardStore
import dev.glasscast.app.core.SnippetStore
import dev.glasscast.app.core.SpecialDataRepository
import dev.glasscast.app.core.ai.AiActionStore
import dev.glasscast.app.core.ai.AiProvider
import dev.glasscast.app.core.ai.AiSettingsStore
import dev.glasscast.app.core.ai.AiVariants
import dev.glasscast.app.core.text.TextEngineHost
import dev.glasscast.app.core.icons.AppIconMapper
import dev.glasscast.app.core.icons.FavoritesStore
import dev.glasscast.app.core.CurrencyRates
import dev.glasscast.app.core.icons.GestureSlotsStore
import dev.glasscast.app.core.settings.AppearanceStore

class GlassCastApp : Application() {
    lateinit var appRepository: AppRepository
        private set
    lateinit var clipboardStore: ClipboardStore
        private set
    lateinit var snippetStore: SnippetStore
        private set
    lateinit var currencyRates: CurrencyRates
        private set

    lateinit var aiSettingsStore: AiSettingsStore
        private set
    lateinit var aiProvider: AiProvider
    lateinit var aiVariants: AiVariants
    lateinit var textEngine: TextEngineHost
        private set
    lateinit var aiActionStore: AiActionStore
        private set

    lateinit var appIconMapper: AppIconMapper
        private set
    lateinit var favoritesStore: FavoritesStore
        private set
    lateinit var gestureSlotsStore: GestureSlotsStore
        private set
    lateinit var specialDataRepository: SpecialDataRepository
        private set
    lateinit var appearanceStore: AppearanceStore
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        appRepository = AppRepository(this)
        clipboardStore = ClipboardStore(this)
        snippetStore = SnippetStore(this)
        currencyRates = CurrencyRates(this)
        aiSettingsStore = AiSettingsStore(this)
        aiProvider = AiProvider(aiSettingsStore)
        aiVariants = AiVariants(aiProvider)
        textEngine = TextEngineHost(this)
        aiActionStore = AiActionStore(this)
        appIconMapper = AppIconMapper(this)
        favoritesStore = FavoritesStore(this)
        gestureSlotsStore = GestureSlotsStore(this)
        specialDataRepository = SpecialDataRepository(this)
        appearanceStore = AppearanceStore(this)
    }

    companion object {
        lateinit var instance: GlassCastApp
            private set
    }
}
