package com.transit.saver

import android.app.Application
import com.transit.saver.data.AuthRepository
import com.transit.saver.data.NumbersRepository
import com.transit.saver.data.PurchaseAttemptStore
import com.transit.saver.data.TicketsRepository
import com.transit.saver.data.TokenStore
import com.transit.saver.garmin.ArmedActivationStore
import com.transit.saver.garmin.GarminBridgeState
import com.transit.saver.network.ApiClient

/** Minimal service locator holding app-wide singletons. */
class MainApplication : Application() {
    val numbersRepository by lazy { NumbersRepository(this) }
    val tokenStore by lazy { TokenStore(this) }
    val apiClient by lazy { ApiClient(tokenStore) }
    val authRepository by lazy { AuthRepository(apiClient.auth, tokenStore) }
    val purchaseAttemptStore by lazy { PurchaseAttemptStore(this) }
    val ticketsRepository by lazy { TicketsRepository(apiClient.mobilly, purchaseAttemptStore) }

    // Garmin watch bridge — armed activation the watch fires, plus its live status for the UI.
    val armedActivationStore by lazy { ArmedActivationStore(this) }
    val garminBridgeState by lazy { GarminBridgeState() }
}