package com.Lia.assistant.voice

import java.util.Locale

enum class IncomingMediaType(val labelHindi: String) {
    TEXT("text"),
    PHOTO("फोटो"),
    VIDEO("वीडियो"),
    VOICE_NOTE("वॉइस नोट"),
    AUDIO("ऑडियो"),
    DOCUMENT("फ़ाइल")
}

enum class AppCategory(val labelHindi: String, val allowAutoReplyByPolicy: Boolean) {
    CHAT("चैट", true),
    SOCIAL("सोशल", true),
    VIDEO("वीडियो", true),
    EMAIL("ईमेल", false),
    WORK_MEETING("काम/मीटिंग", false),
    COMMERCE_DELIVERY("ऑर्डर/डिलीवरी", false),
    TRAVEL("यात्रा", false),
    FINANCE_SENSITIVE("बैंक/UPI", false),
    GOVERNMENT("सरकारी", false),
    HEALTH("स्वास्थ्य", false),
    EDUCATION("पढ़ाई", false),
    NEWS("समाचार", false),
    SYSTEM("सिस्टम", false),
    OTHER("अन्य", false)
}

enum class MessageRiskLevel(val priority: Int, val labelHindi: String) {
    THREAT_OR_ABUSE(5, "धमकी/ख़तरा"),
    URGENT(4, "तुरंत/ज़रूरी"),
    SENSITIVE_MONEY_OTP(4, "पैसे/बैंक/OTP"),
    SCAM_OR_SPAM(3, "स्पैम/ठगी शक"),
    LINK_WARNING(3, "लिंक चेतावनी"),
    PERSONAL_PRIVATE(3, "निजी जानकारी"),
    NORMAL(1, "सामान्य")
}

/**
 * Pure-Kotlin classifier for incoming notifications across WhatsApp, YouTube, Facebook,
 * Instagram, Telegram, SMS, email, work, delivery, travel, banking/UPI, and government apps.
 * Never allows auto-reply to finance, OTP, government, or system notifications.
 */
object IncomingMessageClassifier {
    private val packageMap: Map<String, Pair<String, AppCategory>> = mapOf(
        "com.whatsapp" to ("WhatsApp" to AppCategory.CHAT),
        "com.whatsapp.w4b" to ("WhatsApp Business" to AppCategory.CHAT),
        "org.telegram.messenger" to ("Telegram" to AppCategory.CHAT),
        "org.telegram.messenger.web" to ("Telegram" to AppCategory.CHAT),
        "org.thunderdog.challegram" to ("Telegram" to AppCategory.CHAT),
        "org.thoughtcrime.securesms" to ("Signal" to AppCategory.CHAT),
        "com.google.android.apps.messaging" to ("SMS" to AppCategory.CHAT),
        "com.android.mms" to ("SMS" to AppCategory.CHAT),
        "com.samsung.android.messaging" to ("SMS" to AppCategory.CHAT),
        "com.facebook.orca" to ("Messenger" to AppCategory.SOCIAL),
        "com.facebook.katana" to ("Facebook" to AppCategory.SOCIAL),
        "com.facebook.pages.app" to ("Facebook Pages" to AppCategory.SOCIAL),
        "com.instagram.android" to ("Instagram" to AppCategory.SOCIAL),
        "com.twitter.android" to ("X" to AppCategory.SOCIAL),
        "com.snapchat.android" to ("Snapchat" to AppCategory.SOCIAL),
        "com.linkedin.android" to ("LinkedIn" to AppCategory.SOCIAL),
        "com.reddit.frontpage" to ("Reddit" to AppCategory.SOCIAL),
        "com.pinterest" to ("Pinterest" to AppCategory.SOCIAL),
        "in.mohalla.sharechat" to ("ShareChat" to AppCategory.SOCIAL),
        "in.mohalla.video" to ("Moj" to AppCategory.SOCIAL),
        "com.discord" to ("Discord" to AppCategory.SOCIAL),
        "com.google.android.youtube" to ("YouTube" to AppCategory.VIDEO),
        "com.google.android.apps.youtube.creator" to ("YouTube Studio" to AppCategory.VIDEO),
        "com.google.android.gm" to ("Gmail" to AppCategory.EMAIL),
        "com.microsoft.office.outlook" to ("Outlook" to AppCategory.EMAIL),
        "com.google.android.apps.tachyon" to ("Google Meet" to AppCategory.WORK_MEETING),
        "com.google.android.apps.meetings" to ("Google Meet" to AppCategory.WORK_MEETING),
        "us.zoom.videomeetings" to ("Zoom" to AppCategory.WORK_MEETING),
        "com.microsoft.teams" to ("Teams" to AppCategory.WORK_MEETING),
        "com.Slack" to ("Slack" to AppCategory.WORK_MEETING),
        "com.slack" to ("Slack" to AppCategory.WORK_MEETING),
        "com.skype.raider" to ("Skype" to AppCategory.WORK_MEETING),
        "com.google.android.calendar" to ("Calendar" to AppCategory.WORK_MEETING),
        "in.amazon.mShop.android.shopping" to ("Amazon" to AppCategory.COMMERCE_DELIVERY),
        "com.flipkart.android" to ("Flipkart" to AppCategory.COMMERCE_DELIVERY),
        "com.application.zomato" to ("Zomato" to AppCategory.COMMERCE_DELIVERY),
        "in.swiggy.android" to ("Swiggy" to AppCategory.COMMERCE_DELIVERY),
        "com.ubercab" to ("Uber" to AppCategory.TRAVEL),
        "com.olacabs.customer" to ("Ola" to AppCategory.TRAVEL),
        "cris.org.in.prs.ima" to ("IRCTC" to AppCategory.TRAVEL),
        "com.makemytrip" to ("MakeMyTrip" to AppCategory.TRAVEL),
        "com.phonepe.app" to ("PhonePe" to AppCategory.FINANCE_SENSITIVE),
        "com.google.android.apps.nbu.paisa.user" to ("Google Pay" to AppCategory.FINANCE_SENSITIVE),
        "net.one97.paytm" to ("Paytm" to AppCategory.FINANCE_SENSITIVE),
        "com.digilocker.android" to ("DigiLocker" to AppCategory.GOVERNMENT),
        "in.gov.umang.negd.g2c" to ("UMANG" to AppCategory.GOVERNMENT),
        "in.gov.uidai.mAadhaarPlus" to ("mAadhaar" to AppCategory.GOVERNMENT)
    )

    fun appLabelForPackage(packageName: String): String? {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        packageMap[pkg]?.let { return it.first }
        return when {
            pkg.contains("bank") || pkg.contains("hdfc") || pkg.contains("icici") ||
                pkg.contains("sbi") || pkg.contains("axis") || pkg.contains("kotak") -> "Bank"
            pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("incallui") -> "Phone Call"
            else -> null
        }
    }

    fun categoryForPackage(packageName: String): AppCategory {
        val pkg = packageName.trim().lowercase(Locale.ROOT)
        packageMap[pkg]?.let { return it.second }
        return when {
            pkg.contains("bank") || pkg.contains("hdfc") || pkg.contains("icici") ||
                pkg.contains("sbi") || pkg.contains("axis") || pkg.contains("kotak") ||
                pkg.contains("upi") || pkg.contains("pay") -> AppCategory.FINANCE_SENSITIVE
            pkg.contains("gov") || pkg.contains("nic.in") -> AppCategory.GOVERNMENT
            pkg.contains("health") || pkg.contains("hospital") || pkg.contains("pharma") -> AppCategory.HEALTH
            pkg.contains("school") || pkg.contains("edu") || pkg.contains("classroom") -> AppCategory.EDUCATION
            pkg.contains("news") -> AppCategory.NEWS
            pkg.startsWith("android") || pkg.contains("systemui") -> AppCategory.SYSTEM
            else -> AppCategory.OTHER
        }
    }

    fun detectMediaType(rawText: String): IncomingMediaType {
        val text = rawText.trim().lowercase(Locale.ROOT)
        return when {
            text.contains("voice message") || text.contains("voice note") ||
                text.contains("वॉइस मैसेज") || text.contains("वॉइस नोट") ||
                text.contains("🎤") -> IncomingMediaType.VOICE_NOTE
            text.contains("photo") || text.contains("image") || text.contains("फ़ोटो") ||
                text.contains("फोटो") || text.contains("तस्वीर") || text.contains("📷") -> IncomingMediaType.PHOTO
            text.contains("video") || text.contains("वीडियो") || text.contains("🎥") -> IncomingMediaType.VIDEO
            text.contains("audio") || text.contains("ऑडियो") || text.contains("🎵") -> IncomingMediaType.AUDIO
            text.contains("document") || text.contains("pdf") || text.contains("फ़ाइल") ||
                text.contains("फाइल") || text.contains("📄") -> IncomingMediaType.DOCUMENT
            else -> IncomingMediaType.TEXT
        }
    }

    fun isSensitiveMessage(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return false
        val keywords = listOf(
            "otp", "one time password", "ओटीपी",
            "password", "passcode", "pin", "पासवर्ड", "पिन",
            "bank", "account", "ifsc", "upi", "gpay", "phonepe", "paytm", "cvv", "card number",
            "बैंक", "खाता", "यूपीआई", "कार्ड",
            "rs.", "rs ", "inr", "₹", "rupees", "paise", "money", "payment", "transfer", "loan", "refund",
            "पैसे", "रुपये", "रुपए", "पेमेंट", "ट्रांसफर", "उधार", "लोन",
            "aadhaar", "aadhar", "pan card", "आधार", "पैन"
        )
        return keywords.any { text.contains(it) }
    }

    fun classifyRisk(
        rawText: String,
        category: AppCategory = AppCategory.CHAT,
        customUrgentWords: List<String> = emptyList()
    ): MessageRiskLevel {
        val text = rawText.trim().lowercase(Locale.ROOT)
        if (text.isEmpty()) return MessageRiskLevel.NORMAL

        val threatWords = listOf(
            "जान से", "मार दूँगा", "मार दूंगा", "धमकी", "पुलिस केस", "बर्बाद",
            "kill", "threat", "blackmail", "leak photo", "वायरल कर दूंगा", "वायरल कर दूँगा"
        )
        if (threatWords.any { text.contains(it) }) return MessageRiskLevel.THREAT_OR_ABUSE

        if (category == AppCategory.FINANCE_SENSITIVE || isSensitiveMessage(text)) {
            return MessageRiskLevel.SENSITIVE_MONEY_OTP
        }

        val urgentWords = listOf(
            "तुरंत", "ज़रूरी", "जरूरी", "जल्दी", "आपातकाल", "इमरजेंसी", "अस्पताल", "हादसा", "एक्सीडेंट",
            "urgent", "emergency", "asap", "hospital", "accident", "call immediately", "missed call"
        ) + customUrgentWords.map { it.trim().lowercase(Locale.ROOT) }.filter { it.length >= 2 }
        if (urgentWords.any { text.contains(it) }) return MessageRiskLevel.URGENT

        val scamWords = listOf(
            "lottery", "jackpot", "prize", "winner", "free gift", "kyc expire", "block your account",
            "लॉटरी", "इनाम", "जीते हैं", "केवाईसी", "बंद हो जाएगा", "क्लिक करें", "earn money daily"
        )
        if (scamWords.any { text.contains(it) }) return MessageRiskLevel.SCAM_OR_SPAM

        if (containsSuspiciousLink(text)) return MessageRiskLevel.LINK_WARNING

        val privateInfoWords = listOf(
            "address", "location", "where are you", "live location", "private photo", "selfie bhejo",
            "पता बताओ", "घर का पता", "लोकेशन भेजो", "निजी फोटो", "तबीयत कैसी", "रिपोर्ट भेजो"
        )
        if (privateInfoWords.any { text.contains(it) }) return MessageRiskLevel.PERSONAL_PRIVATE

        return MessageRiskLevel.NORMAL
    }

    fun containsSuspiciousLink(rawText: String): Boolean {
        val text = rawText.lowercase(Locale.ROOT)
        return text.contains("http://") ||
            text.contains("https://") ||
            text.contains("bit.ly/") ||
            text.contains("tinyurl.com/") ||
            text.contains(".xyz") ||
            text.contains("t.me/") ||
            text.contains("www.")
    }

    fun isLikelyUnknownNumber(sender: String): Boolean {
        val digits = sender.filter { it.isDigit() }
        val letters = sender.count { it.isLetter() }
        return digits.length >= 7 && letters <= 2
    }

    fun isHumanIdentityQuestion(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        val markers = listOf(
            "क्या आप इंसान", "इंसान हो", "आप रोबोट", "बॉट हो", "कौन बोल रहा", "असिस्टेंट हो",
            "are you human", "are you a bot", "are you real", "who is this", "are you ai", "jitendra ho"
        )
        return markers.any { text.contains(it) }
    }

    fun isMeetingOrPromiseRequest(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        val markers = listOf(
            "कब मिलोगे", "मिलने आ", "मीटिंग फिक्स", "पक्का", "वादा", "आना है", "कन्फर्म",
            "meet", "confirm", "promise", "appointment", "tomorrow at", "कल कितने बजे"
        )
        return markers.any { text.contains(it) }
    }

    fun isMissedCallText(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        return text.contains("missed call") || text.contains("मिस्ड कॉल") || text.contains("missed voice call")
    }

    fun isAbusiveOrSpamComment(rawText: String): Boolean {
        val text = rawText.trim().lowercase(Locale.ROOT)
        val markers = listOf("subscribe my channel", "check my profile", "whatsapp me +", "बकवास", "गधा", "कुत्ता", "scam", "fake")
        return markers.any { text.contains(it) }
    }

    fun detectLanguageCode(rawText: String): String {
        val hasDevanagari = rawText.any { it in '\u0900'..'\u097F' }
        if (hasDevanagari) return "hi"
        val lower = rawText.lowercase(Locale.ROOT)
        val hinglishHints = listOf("kya", "kaise", "hai", "nahi", "haan", "bhai", "ji", "bhejo", "baat", "kab", "aao", "mera")
        if (hinglishHints.count { lower.contains(it) } >= 2) return "hi"
        return "en"
    }
}
