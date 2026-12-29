package com.naimish.opendeepx.security

import com.naimish.opendeepx.model.AgentStateHub

/**
 * Central safety gate shared by both the in-app Agent and the local MCP server.
 * Blocks automation on UPI/banking apps, password fields, Pause-for-Banking mode,
 * or when the STOP kill-switch is engaged. Flags send/delete/payment actions for confirmation.
 */
object SafetyGuard {

    private val BANKING_PACKAGE_FRAGMENTS = listOf(
        "paisa", "phonepe", "paytm", "bhim", "sbi", "hdfc", "icici", "axis",
        "kotak", "bob", "pnb", "canara", "unionbank", "cred", "mobikwik",
        "freecharge", "amazonpay", "upi", "bank", "razorpay", "stripe",
        "zerodha", "groww", "upstox", "angelone", "jupiter", "fi.money", "slice"
    )

    private val RISKY_KEYWORDS = listOf(
        "send", "delete", "remove", "pay", "checkout", "transfer",
        "confirm payment", "place order", "uninstall", "reset", "erase"
    )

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
        if (foregroundPkg.isNotBlank() && isBankingPackage(foregroundPkg)) {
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
        val combined = "$action $detail".lowercase()
        return RISKY_KEYWORDS.any { combined.contains(it) }
    }

    enum class BlockReason(val message: String) {
        STOP_ENGAGED("Blocked: STOP kill-switch is active."),
        PAUSED_FOR_BANKING("Blocked: Pause for Banking is enabled."),
        BANKING_APP("Blocked: Foreground app is a UPI/banking app (auto-paused)."),
        PASSWORD_FIELD("Blocked: Password field visible on screen — hand_to_user required.")
    }
}
