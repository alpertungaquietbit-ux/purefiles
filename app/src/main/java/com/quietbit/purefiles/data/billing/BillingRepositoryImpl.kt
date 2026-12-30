package com.quietbit.purefiles.data.billing

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.quietbit.purefiles.BuildConfig
import com.quietbit.purefiles.domain.repository.BillingRepository
import com.quietbit.purefiles.domain.repository.SettingsRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BillingRepositoryImpl @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository
) : BillingRepository, PurchasesUpdatedListener {

    companion object {
        const val PRODUCT_PRO_LIFETIME = "pro_lifetime_unlock"
        const val PRODUCT_TIP_COFFEE = "tip_coffee"
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val _isProUnlocked = MutableStateFlow(false)
    override val isProUnlocked: StateFlow<Boolean> = _isProUnlocked.asStateFlow()

    private val _proPrice = MutableStateFlow("$4.99")
    override val proPrice: StateFlow<String> = _proPrice.asStateFlow()

    private val _coffeePrice = MutableStateFlow("$2.99")
    override val coffeePrice: StateFlow<String> = _coffeePrice.asStateFlow()

    private val cachedProducts = mutableMapOf<String, ProductDetails>()
    private var pendingPurchaseResult: CompletableDeferred<Result<Boolean>>? = null

    private val billingClient: BillingClient by lazy {
        BillingClient.newBuilder(context)
            .setListener(this)
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .build()
    }

    init {
        scope.launch {
            settingsRepository.settingsFlow.collect { settings ->
                _isProUnlocked.value = settings.isProUnlocked
            }
        }
        if (!BuildConfig.MOCK_BILLING_ENABLED) {
            connectIfNeeded()
        }
    }

    private fun connectIfNeeded(onConnected: (() -> Unit)? = null) {
        if (billingClient.isReady) {
            onConnected?.invoke()
            return
        }
        runCatching {
            billingClient.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                        queryProducts()
                        scope.launch { refreshPurchases() }
                        onConnected?.invoke()
                    }
                }

                override fun onBillingServiceDisconnected() = Unit
            })
        }
    }

    private fun queryProducts() {
        val productList = listOf(PRODUCT_PRO_LIFETIME, PRODUCT_TIP_COFFEE).map { id ->
            QueryProductDetailsParams.Product.newBuilder()
                .setProductId(id)
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
        }
        val params = QueryProductDetailsParams.newBuilder().setProductList(productList).build()
        billingClient.queryProductDetailsAsync(params) { result, detailsList ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                for (detail in detailsList) {
                    cachedProducts[detail.productId] = detail
                    val formatted = detail.oneTimePurchaseOfferDetails?.formattedPrice ?: continue
                    if (detail.productId == PRODUCT_PRO_LIFETIME) _proPrice.value = formatted
                    if (detail.productId == PRODUCT_TIP_COFFEE) _coffeePrice.value = formatted
                }
            }
        }
    }

    override suspend fun refreshPurchases() {
        if (BuildConfig.MOCK_BILLING_ENABLED) {
            _isProUnlocked.value = settingsRepository.settingsFlow.first().isProUnlocked
            return
        }
        if (!billingClient.isReady) {
            connectIfNeeded()
            return
        }
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        billingClient.queryPurchasesAsync(params) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                handlePurchasesList(purchases)
            }
        }
    }

    override suspend fun purchasePro(activityProvider: () -> Activity?): Result<Boolean> {
        if (BuildConfig.MOCK_BILLING_ENABLED) {
            settingsRepository.setProUnlocked(true)
            _isProUnlocked.value = true
            return Result.success(true)
        }
        return launchBillingFlowFor(PRODUCT_PRO_LIFETIME, activityProvider)
    }

    override suspend fun purchaseCoffeeTip(activityProvider: () -> Activity?): Result<Boolean> {
        if (BuildConfig.MOCK_BILLING_ENABLED) {
            return Result.success(true)
        }
        return launchBillingFlowFor(PRODUCT_TIP_COFFEE, activityProvider)
    }

    private suspend fun launchBillingFlowFor(
        productId: String,
        activityProvider: () -> Activity?
    ): Result<Boolean> {
        val activity = activityProvider()
            ?: return Result.failure(IllegalStateException("Activity not available"))
        val details = cachedProducts[productId]
            ?: return Result.failure(IllegalStateException("Google Play Store product unavailable offline"))

        val deferred = CompletableDeferred<Result<Boolean>>()
        pendingPurchaseResult = deferred

        val flowParams = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(
                listOf(
                    BillingFlowParams.ProductDetailsParams.newBuilder()
                        .setProductDetails(details)
                        .build()
                )
            )
            .build()

        val launchResult = billingClient.launchBillingFlow(activity, flowParams)
        if (launchResult.responseCode != BillingClient.BillingResponseCode.OK) {
            pendingPurchaseResult = null
            return Result.failure(IllegalStateException(launchResult.debugMessage))
        }
        return deferred.await()
    }

    override fun onPurchasesUpdated(result: BillingResult, purchases: MutableList<Purchase>?) {
        when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                if (purchases != null) {
                    handlePurchasesList(purchases)
                }
                pendingPurchaseResult?.complete(Result.success(true))
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                pendingPurchaseResult?.complete(Result.success(false))
            }
            else -> {
                pendingPurchaseResult?.complete(
                    Result.failure(IllegalStateException(result.debugMessage))
                )
            }
        }
        pendingPurchaseResult = null
    }

    private fun handlePurchasesList(purchases: List<Purchase>) {
        var proFound = false
        for (purchase in purchases) {
            if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                if (purchase.products.contains(PRODUCT_PRO_LIFETIME)) {
                    proFound = true
                    if (!purchase.isAcknowledged) {
                        val ack = AcknowledgePurchaseParams.newBuilder()
                            .setPurchaseToken(purchase.purchaseToken)
                            .build()
                        billingClient.acknowledgePurchase(ack) {}
                    }
                }
                if (purchase.products.contains(PRODUCT_TIP_COFFEE)) {
                    val consume = ConsumeParams.newBuilder()
                        .setPurchaseToken(purchase.purchaseToken)
                        .build()
                    billingClient.consumeAsync(consume) { _, _ -> }
                }
            }
        }
        if (proFound) {
            scope.launch {
                settingsRepository.setProUnlocked(true)
                _isProUnlocked.value = true
            }
        }
    }
}
