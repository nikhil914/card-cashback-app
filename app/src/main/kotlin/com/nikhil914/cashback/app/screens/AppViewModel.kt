package com.nikhil914.cashback.app.screens

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.nikhil914.cashback.app.prefs.UiPrefs
import com.nikhil914.cashback.app.prefs.UiPrefsState
import com.nikhil914.cashback.capture.InboxScanner
import com.nikhil914.cashback.capture.ScanProgress
import com.nikhil914.cashback.data.db.AppDatabase
import com.nikhil914.cashback.data.db.CashbackPostedEntity
import com.nikhil914.cashback.data.db.MerchantOverrideEntity
import com.nikhil914.cashback.data.db.OfferEntity
import com.nikhil914.cashback.data.db.PaymentEntity
import com.nikhil914.cashback.data.db.RawMessageEntity
import com.nikhil914.cashback.data.db.TransactionEntity
import com.nikhil914.cashback.data.db.UserCardEntity
import com.nikhil914.cashback.data.db.UserTemplateEntity
import com.nikhil914.cashback.data.db.WakeEventEntity
import com.nikhil914.cashback.data.repo.BackupManager
import com.nikhil914.cashback.data.repo.CatalogRepository
import com.nikhil914.cashback.data.repo.CategoryBrain
import com.nikhil914.cashback.app.ai.OnDeviceAi
import com.nikhil914.cashback.app.ai.SmartAssist
import com.nikhil914.cashback.app.ai.Answer
import com.nikhil914.cashback.engine.MonthForecast
import com.nikhil914.cashback.engine.Forecaster
import com.nikhil914.cashback.engine.HeldCard
import com.nikhil914.cashback.engine.MonthlyPlan
import com.nikhil914.cashback.engine.Nudges
import com.nikhil914.cashback.engine.CategoryRoute
import com.nikhil914.cashback.parser.smart.CategoryGuess
import com.nikhil914.cashback.data.repo.CatalogUpdate
import com.nikhil914.cashback.data.repo.ChangeBus
import com.nikhil914.cashback.data.repo.Ingest
import com.nikhil914.cashback.data.repo.Portfolio
import com.nikhil914.cashback.data.repo.PortfolioSnapshot
import com.nikhil914.cashback.data.repo.Settings
import com.nikhil914.cashback.data.repo.SettingsRepository
import com.nikhil914.cashback.data.repo.WakeLog
import com.nikhil914.cashback.engine.Money
import com.nikhil914.cashback.engine.model.Catalog
import com.nikhil914.cashback.engine.model.Category
import com.nikhil914.cashback.engine.model.RuleVersion
import com.nikhil914.cashback.parser.Merchants
import com.nikhil914.cashback.parser.Template
import com.nikhil914.cashback.parser.Templates
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.math.BigDecimal
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class AppViewModel @Inject constructor(
    private val db: AppDatabase,
    private val portfolio: Portfolio,
    val catalogRepo: CatalogRepository,
    private val settingsRepo: SettingsRepository,
    private val scanner: InboxScanner,
    private val ingest: Ingest,
    private val wakeLog: WakeLog,
    private val bus: ChangeBus,
    private val backup: BackupManager,
    private val uiPrefsRepo: UiPrefs,
    private val brain: CategoryBrain,
    val smart: SmartAssist,
    val nano: OnDeviceAi,
) : ViewModel() {

    init {
        launch { brain.suggester() }
    }

    val ui: StateFlow<UiPrefsState> = uiPrefsRepo.prefs
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiPrefsState())

    fun setUi(block: suspend UiPrefs.() -> Unit) = launch { uiPrefsRepo.block() }

    val snapshot: StateFlow<PortfolioSnapshot?> = portfolio.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val settings: StateFlow<Settings> = settingsRepo.settings
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), Settings())

    val catalog: StateFlow<Catalog> = catalogRepo.catalog

    val scanProgress: StateFlow<ScanProgress> = scanner.progress

    val recentTransactions: Flow<List<TransactionEntity>> = db.transactions().observeRecent(1000)

    @OptIn(ExperimentalCoroutinesApi::class)
    val offers: Flow<List<OfferEntity>> = portfolio.days().flatMapLatest { db.offers().observeActive(it.toEpochDay()) }

    val payments: Flow<List<PaymentEntity>> = db.bills().observePayments()

    val wakes: Flow<List<WakeEventEntity>> = wakeLog.observe()

    val reviewMessages: Flow<List<RawMessageEntity>> = db.misc().observeReview()

    val cards: Flow<List<UserCardEntity>> = db.cards().observeAll()

    fun launch(block: suspend () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) { block() }
    }

    // Cards

    suspend fun card(id: Long): UserCardEntity? = withContext(Dispatchers.IO) { db.cards().byId(id) }

    fun saveCard(card: UserCardEntity, onSaved: (Long) -> Unit = {}) = launch {
        val id = if (card.id == 0L) db.cards().insert(card) else card.id.also { db.cards().update(card) }
        bus.notify("CARD")
        withContext(Dispatchers.Main) { onSaved(id) }
    }

    fun deleteCard(card: UserCardEntity) = launch {
        db.cards().delete(card)
        bus.notify("CARD")
    }

    fun setPosted(cardId: Long, periodStart: LocalDate, amount: BigDecimal?) = launch {
        val existing = db.bills().posted(cardId, periodStart.toEpochDay())
        db.bills().upsertPosted(
            CashbackPostedEntity(existing?.id ?: 0, cardId, periodStart.toEpochDay(), amount?.let(Money::toFils) ?: 0),
        )
        bus.notify("POSTED")
    }

    // Transactions

    suspend fun transaction(id: Long): TransactionEntity? = withContext(Dispatchers.IO) { db.transactions().byId(id) }

    fun saveTransaction(t: TransactionEntity) = launch {
        if (t.id == 0L) db.transactions().insert(t) else db.transactions().update(t)
        bus.notify("TXN")
    }

    fun deleteTransaction(t: TransactionEntity) = launch {
        db.transactions().delete(t)
        bus.notify("TXN")
    }

    fun confirmTransaction(t: TransactionEntity) = launch {
        db.transactions().update(t.copy(confirmed = true, needsReview = false))
        bus.notify("TXN")
    }

    /** Applies a category to every past and future transaction at this merchant. */
    fun fixCategory(merchantName: String, category: Category) = launch {
        db.misc().upsertOverride(MerchantOverrideEntity(merchantName, category.name))
        db.transactions().recategorise(merchantName, category.name)
        ingest.reloadOverrides()
        bus.notify("CATEGORY")
    }

    fun normaliseMerchant(raw: String): String = Merchants.normalise(raw).name

    /** Confident category for a merchant typed or captured, else OTHER. */
    fun guessCategory(raw: String): Category = brain.guessNow(raw).let { if (it.confident) it.category else Category.OTHER }

    /** Best guess with up to three likely categories, for one-tap chips. */
    fun categoryGuess(raw: String): CategoryGuess = brain.guessNow(raw)

    fun runSmartNow(onDone: () -> Unit) = launch {
        smart.onForeground(force = true)
        withContext(Dispatchers.Main) { onDone() }
    }

    suspend fun ask(question: String): Answer? = withContext(Dispatchers.IO) { smart.answer(question, snapshot.value) }

    /** This month's spend forecast from up to six months of history. */
    suspend fun forecast(): MonthForecast = withContext(Dispatchers.IO) {
        Forecaster.forecast(portfolio.recentSpends(months = 6), portfolio.today())
    }

    fun routes(plan: MonthlyPlan, cards: List<HeldCard>): List<CategoryRoute> = Nudges.routes(plan, cards)

    // Payments

    fun addPayment(cardId: Long, amount: BigDecimal, at: Long = System.currentTimeMillis()) = launch {
        db.bills().insertPayment(PaymentEntity(userCardId = cardId, amountFils = Money.toFils(amount), date = at, source = "MANUAL"))
        bus.notify("PAYMENT")
    }

    fun confirmPayment(p: PaymentEntity, keep: Boolean) = launch {
        if (keep) db.bills().updatePayment(p.copy(confirmed = true)) else db.bills().deletePayment(p)
        bus.notify("PAYMENT")
    }

    // Offers

    fun dismissOffer(o: OfferEntity) = launch {
        db.offers().update(o.copy(dismissed = true))
        bus.notify("OFFER")
    }

    // Rules

    fun confirmRules(cardId: String, rule: RuleVersion, onDone: () -> Unit) = launch {
        catalogRepo.confirmRules(cardId, rule)
        bus.notify("RULES")
        withContext(Dispatchers.Main) { onDone() }
    }

    fun resetRules(cardId: String) = launch {
        catalogRepo.resetRules(cardId)
        bus.notify("RULES")
    }

    // Capture

    fun fullScan(onDone: (Int) -> Unit = {}) = launch {
        val n = scanner.fullScan()
        withContext(Dispatchers.Main) { onDone(n) }
    }

    fun saveTemplate(sender: String, bank: String, type: String, pattern: String, onDone: (Boolean) -> Unit) = launch {
        val ok = runCatching { Templates.compile(Template(bank, type, pattern = pattern)) }.isSuccess
        if (ok) {
            val json = Templates.encode(listOf(Template(bank, type, pattern = pattern, sender = sender))).removePrefix("[").removeSuffix("]")
            db.misc().insertTemplate(UserTemplateEntity(sender = sender, json = json))
            ingest.reloadTemplates()
        }
        withContext(Dispatchers.Main) { onDone(ok) }
    }

    // Settings

    fun setSetting(block: suspend SettingsRepository.() -> Unit) = launch { settingsRepo.block() }

    fun checkCatalog(onResult: (String) -> Unit) = launch {
        val r = catalogRepo.download(settings.value.catalogUrl)
        settingsRepo.setLastCatalogCheck(System.currentTimeMillis())
        withContext(Dispatchers.Main) { onResult(describe(r)) }
    }

    fun importCatalog(text: String, onResult: (String) -> Unit) = launch {
        val r = catalogRepo.import(text)
        withContext(Dispatchers.Main) { onResult(describe(r)) }
    }

    private fun describe(r: CatalogUpdate) = when (r) {
        is CatalogUpdate.Updated -> "Catalog version ${r.version} loaded, ${r.changedCards.size} cards changed"
        CatalogUpdate.NotNewer -> "Already up to date"
        is CatalogUpdate.Failed -> "Failed: ${r.reason}"
    }

    fun exportBackup(passphrase: CharArray, onResult: (ByteArray?) -> Unit) = launch {
        val bytes = runCatching { backup.export(passphrase) }.getOrNull()
        withContext(Dispatchers.Main) { onResult(bytes) }
    }

    fun importBackup(data: ByteArray, passphrase: CharArray, onResult: (String) -> Unit) = launch {
        val msg = runCatching { backup.import(data, passphrase); "Backup restored" }.getOrElse { "Restore failed: wrong passphrase or file" }
        bus.notify("RESTORE")
        withContext(Dispatchers.Main) { onResult(msg) }
    }

    suspend fun averageSpend(): Map<Category, BigDecimal> = withContext(Dispatchers.IO) { portfolio.averageSpend() }

    suspend fun recentSpends() = withContext(Dispatchers.IO) { portfolio.recentSpends() }
}
