package com.naimish.opendeepx.security

import com.naimish.opendeepx.OpenDeepXApp
import com.naimish.opendeepx.model.AgentStateHub

/**
 * Central safety gate shared by both the in-app Agent and the local MCP server.
 * Adapted from MIT joungminsung/OpenPhoneUse ConfirmPolicyGate.kt categories.
 */
object SafetyGuard {

    private val BANKING_PACKAGE_FRAGMENTS = listOf(
        "paisa", "phonepe", "paytm", "bhim", "sbi", "hdfc", "icici", "axis",
        "kotak", "bob", "pnb", "canara", "unionbank", "cred", "mobikwik",
        "freecharge", "amazonpay", "upi", "bank", "razorpay", "stripe",
        "zerodha", "groww", "upstox", "angelone", "jupiter", "fi.money", "slice"
    )

    private val SEND_WORDS = listOf("send", "post", "reply", "submit")
    private val DELETE_WORDS = listOf("delete", "remove", "uninstall", "erase", "reset")
    private val PAY_WORDS = listOf("pay", "checkout", "transfer", "confirm payment", "place order")

    fun isBankingPackage(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        return BANKING_PACKAGE_FRAGMENTS.any { pkg.contains(it) }
    }

    fun checkExecutionAllowed(
        foregroundPkg: String,
        hasPasswordField: Boolean
    ): BlockReason? {
        if (AgentStateHub.stopKillSwitch.value) {
            return BlockReason.STOP_ENGAGED
        }
        if (AgentStateHub.pausedForBanking.value) {
            return BlockReason.PAUSED_FOR_BANKING
        }
        val autoPause = runCatching { OpenDeepXApp.instance.prefs.bankAutoPauseEnabled }.getOrDefault(true)
        if (autoPause && foregroundPkg.isNotBlank() && isBankingPackage(foregroundPkg)) {
            AgentStateHub.setAutoPausedBankPkg(foregroundPkg)
            return BlockReason.BANKING_APP
        } else {
            AgentStateHub.setAutoPausedBankPkg(null)
        }
        if (hasPasswordField) {
            return BlockReason.PASSWORD_FIELD
        }
        return null
    }

    fun requiresConfirmation(action: String, detail: String): Boolean {
        val prefs = runCatching { OpenDeepXApp.instance.prefs }.getOrNull()
        val cSend = prefs?.confirmSend ?: true
        val cDel = prefs?.confirmDelete ?: true
        val cPay = prefs?.confirmPayment ?: true
        val combined = "$action $detail".lowercase()
        return (cSend && SEND_WORDS.any { combined.contains(it) }) ||
            (cDel && DELETE_WORDS.any { combined.contains(it) }) ||
            (cPay && PAY_WORDS.any { combined.contains(it) })
    }

    enum class BlockReason(val message: String) {
        STOP_ENGAGED("Blocked: STOP kill-switch is active."),
        PAUSED_FOR_BANKING("Blocked: Pause for Banking is enabled."),
        BANKING_APP("Blocked: Foreground app is a UPI/banking app (auto-paused)."),
        PASSWORD_FIELD("Blocked: Password field visible on screen — hand_to_user required.")
    }
}
