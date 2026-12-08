package com.rhythmcoders.riyasakhi.data.billing

import android.app.Activity
import com.rhythmcoders.riyasakhi.data.repo.SettingsRepository
import com.rhythmcoders.riyasakhi.domain.EntitlementRules
import com.rhythmcoders.riyasakhi.domain.OwnedPurchase
import com.rhythmcoders.riyasakhi.domain.OwnedQuery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the paywall should tell the rider. Null (no message) is the normal state. */
enum class ProMessage { PURCHASED, PENDING, UNAVAILABLE, FAILED, RESTORED, NOTHING_TO_RESTORE }

/**
 * Whether Riyasakhi Pro is unlocked. The answer is cached in DataStore so Pro works offline; it is
 * re-checked with Google Play whenever the app starts and whenever the rider taps "Restore".
 */
class ProManager(
    private val settings: SettingsRepository,
    private val gateway: BillingGateway,
    private val scope: CoroutineScope,
) {
    /** Cached value, available as soon as DataStore has been read. */
    val isPro: StateFlow<Boolean> = settings.proUnlocked.stateIn(scope, SharingStarted.Eagerly, false)

    /** The stored flag itself, for code that may run before [isPro] has been loaded. */
    suspend fun isProNow(): Boolean = settings.proUnlocked.first()

    private val _price = MutableStateFlow<String?>(null)

    /** The price as Play formats it for the rider's country; null until loaded or if unavailable. */
    val price: StateFlow<String?> = _price.asStateFlow()

    private val _message = MutableStateFlow<ProMessage?>(null)
    val message: StateFlow<ProMessage?> = _message.asStateFlow()

    private val _working = MutableStateFlow(false)
    val working: StateFlow<Boolean> = _working.asStateFlow()

    init {
        gateway.setListener { event -> scope.launch { onPurchaseEvent(event) } }
    }

    data class Outcome(val isPro: Boolean, val verified: Boolean, val pending: Boolean)

    /** Asks Play who owns what and updates the cache. Never shows anything to the rider. */
    suspend fun refresh(): Outcome {
        val decision = EntitlementRules.decide(gateway.queryOwned(), cachedPro = settings.proUnlocked.first())
        return apply(decision.verified, decision.isPro, decision.toAcknowledge, decision.pending)
    }

    suspend fun loadPrice() {
        _price.value = gateway.loadPrice()
    }

    suspend fun restore() {
        _working.value = true
        _message.value = null
        val outcome = refresh()
        _message.value = when {
            outcome.isPro -> ProMessage.RESTORED
            outcome.pending -> ProMessage.PENDING
            !outcome.verified -> ProMessage.UNAVAILABLE
            else -> ProMessage.NOTHING_TO_RESTORE
        }
        _working.value = false
    }

    suspend fun buy(activity: Activity) {
        _message.value = null
        if (gateway.launchPurchase(activity) == LaunchResult.UNAVAILABLE) _message.value = ProMessage.UNAVAILABLE
    }

    fun dismissMessage() {
        _message.value = null
    }

    private suspend fun onPurchaseEvent(event: PurchaseEvent) {
        when (event) {
            is PurchaseEvent.Purchased -> {
                val decision = EntitlementRules.decide(OwnedQuery.Reachable(event.purchases), cachedPro = isPro.value)
                val outcome = apply(decision.verified, decision.isPro, decision.toAcknowledge, decision.pending)
                if (outcome.isPro) _message.value = ProMessage.PURCHASED
            }
            PurchaseEvent.Pending -> _message.value = ProMessage.PENDING
            PurchaseEvent.Cancelled -> Unit // the rider changed their mind: say nothing
            PurchaseEvent.AlreadyOwned -> if (refresh().isPro) _message.value = ProMessage.RESTORED
            PurchaseEvent.Failed -> _message.value = ProMessage.FAILED
        }
    }

    private suspend fun apply(verified: Boolean, isPro: Boolean, toAcknowledge: OwnedPurchase?, pending: Boolean): Outcome {
        // Unlock first, then acknowledge: the rider has paid, so they get Pro even if acknowledging must be retried.
        if (verified) settings.setProUnlocked(isPro)
        toAcknowledge?.let { gateway.acknowledge(it.token) }
        return Outcome(isPro, verified, pending)
    }
}
