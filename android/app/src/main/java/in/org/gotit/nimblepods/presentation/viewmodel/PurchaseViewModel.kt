package `in`.org.gotit.nimblepods.presentation.viewmodel

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import `in`.org.gotit.nimblepods.billing.BillingManager
import `in`.org.gotit.nimblepods.billing.SubscriptionStatus

data class PurchaseUiState(
    val isPremium: Boolean = false,
    val price: String = "",
    val subscriptionStatus: SubscriptionStatus = SubscriptionStatus.NONE
)

class PurchaseViewModel(application: Application) : AndroidViewModel(application) {
    private val _uiState = MutableStateFlow(PurchaseUiState())
    val uiState = _uiState.asStateFlow()

    init {
        observeBilling()
    }

    private fun observeBilling() {
        viewModelScope.launch {
            combine(
                BillingManager.provider.isPremium,
                BillingManager.provider.price,
                BillingManager.provider.subscriptionStatus
            ) { premium, price, status ->
                PurchaseUiState(isPremium = premium, price = price, subscriptionStatus = status)
            }.collect { state ->
                _uiState.value = state
            }
        }
    }

    fun purchase(context: Context) {
        context.findActivity()?.let(BillingManager.provider::purchase)
    }

    fun restorePurchases() {
        BillingManager.provider.restorePurchases()
    }

    fun manageSubscriptions(context: Context) {
        context.findActivity()?.let(BillingManager.provider::manageSubscriptions)
    }
}

private fun Context.findActivity(): Activity? {
    var current: Context = this
    while (current is ContextWrapper) {
        if (current is Activity) return current
        current = current.baseContext
    }
    return current as? Activity
}
