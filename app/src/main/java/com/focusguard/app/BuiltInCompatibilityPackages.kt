package com.focusguard.app

internal object BuiltInCompatibilityPackages {
    val packages = setOf(
        // Indian Railways.
        "cris.org.in.prs.ima",
        "org.cris.aikyam",
        // Verified Indian bank and UPI apps.
        "com.kotak811mobilebankingapp.instantsavingsupiscanandpayrecharge",
        "com.phonepe.app",
        "com.google.android.apps.nbu.paisa.user",
        "net.one97.paytm",
        "in.org.npci.upiapp",
        "com.sbi.lotusintouch",
        "com.csam.icici.bank.imobile",
        "com.axis.mobile",
        // Other payment apps.
        "com.paypal.android.p2pmobile",
        "com.razorpay.payments.app"
    )

    fun contains(packageName: String): Boolean = packageName in packages
}
