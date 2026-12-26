package com.Lia.assistant.voice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

enum class FamilyRelation(val labelHindi: String) {
    OWNER("मालिक"),
    MUMMY("मम्मी जी"),
    PAPA("पापा जी"),
    DADA("दादा जी"),
    DADI("दादी जी"),
    BAHAN("बहन"),
    BHAI("भाई"),
    JIJA("जीजा जी"),
    MAMI("मामी जी"),
    OTHER_GUEST("मेहमान")
}

/**
 * Pure-Kotlin matcher for identifying who is speaking to the assistant
 * (owner or a family member/guest) and generating the matching respectful tone instructions.
 */
object FamilyRelationMatcher {
    fun detectRelation(rawText: String, ownerName: String = "Jitendra"): FamilyRelation? {
        val text = rawText.trim().lowercase(Locale.ROOT)
            .replace(Regex("[?.,!।\"'():;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
        if (text.isEmpty()) return null

        // Ignore commands directed AT a family member (e.g. "मम्मी को कॉल करो", "भाई को मैसेज भेजो")
        val thirdPartyAction = listOf(
            "को कॉल", "को फोन", "को फ़ोन", "को मैसेज", "को msg", "को whatsapp", "को बता",
            "ko call", "ko phone", "ko message", "ko msg", "ko whatsapp", "ko bata",
            "call ", "message ", "text "
        )
        if (thirdPartyAction.any { text.contains(it) }) return null

        // Order matters: check family relations BEFORE owner name so
        // "मैं जितेंद्र की मम्मी हूँ" / "मैं जितेंद्र का भाई हूँ" don't false-match OWNER.
        if (hasAny(text, "मामी", "mami", "maami")) return FamilyRelation.MAMI
        if (hasAny(text, "दादी", "dadi", "daadi", "grandma", "grandmother")) return FamilyRelation.DADI
        if (hasAny(text, "दादा", "dada", "daada", "grandpa", "grandfather")) return FamilyRelation.DADA
        if (hasAny(text, "जीजा", "जीजू", "jija", "jiju", "jeeja", "jeeju", "brother in law")) return FamilyRelation.JIJA
        if (hasAny(text, "मम्मी", "ममी", "माँ", "माता", "mummy", "mummi", "mom", "mother", "maa")) return FamilyRelation.MUMMY
        if (hasAny(text, "पापा", "पिता", "अब्बा", "papa", "dad", "father", "baba")) return FamilyRelation.PAPA
        if (hasAny(text, "बहन", "दीदी", "बहना", "bahan", "behen", "bhen", "didi", "sister")) return FamilyRelation.BAHAN
        if (hasAny(text, "भाई", "भैया", "भईया", "bhai", "bhaiya", "bhayia", "brother")) return FamilyRelation.BHAI

        // Self-identification returning to owner mode
        val ownerLower = ownerName.trim().lowercase(Locale.ROOT)
        val ownerHindi = IdentityResponder.hindiDisplayName(ownerName, "Jitendra", "जितेंद्र")
            .lowercase(Locale.ROOT)

        val isOwnerReturn = (ownerLower.isNotBlank() && (
            text.contains("मैं $ownerLower") || text.contains("main $ownerLower") ||
                text.contains("i am $ownerLower") || text.contains("it's $ownerLower") ||
                text == ownerLower
            )) || (ownerHindi.isNotBlank() && (
            text.contains("मैं $ownerHindi") || text.contains("हम $ownerHindi") ||
                text == ownerHindi
            ))
        if (isOwnerReturn) return FamilyRelation.OWNER

        return null
    }

    private fun hasAny(text: String, vararg tokens: String): Boolean =
        tokens.any { token ->
            if (token.any { it.code > 127 }) {
                text.contains(token)
            } else {
                Regex("""(?<![a-z])${Regex.escape(token)}(?![a-z])""").containsMatchIn(text)
            }
        }

    fun buildWhoAreYouPrompt(ownerHindi: String): String =
        "Someone just picked up or touched $ownerHindi's phone. Do NOT ask who they are or how they are related to $ownerHindi. " +
            "Just say softly and calmly in Hindi: \"जी, बताइए?\" " +
            "Do NOT share any private chats, passwords, OTPs, bank details, or personal info."

    fun buildRelationTonePrompt(relation: FamilyRelation, ownerHindi: String): String {
        if (relation == FamilyRelation.OWNER) {
            return "$ownerHindi himself is speaking now. Switch smoothly back to your normal warm, sweet, playful companion style for $ownerHindi and greet him briefly."
        }
        val styleLine = when (relation) {
            FamilyRelation.MUMMY ->
                "Speak with warm, loving, respectful daughter-like tone to $ownerHindi's Mummy (address as \"मम्मी जी\")."
            FamilyRelation.PAPA ->
                "Speak with polite, calm, deeply respectful tone to $ownerHindi's Papa (address as \"पापा जी\")."
            FamilyRelation.DADA ->
                "Speak very respectfully, gently, slowly, and clearly to $ownerHindi's Dada ji (greet with \"प्रणाम दादा जी\")."
            FamilyRelation.DADI ->
                "Speak very respectfully, sweetly, gently, and clearly to $ownerHindi's Dadi ji (greet with \"प्रणाम दादी जी\")."
            FamilyRelation.BAHAN ->
                "Speak in a warm, cheerful, friendly sisterly tone to $ownerHindi's sister (address as \"दीदी\" / \"बहन\")."
            FamilyRelation.BHAI ->
                "Speak in a polite, friendly, easygoing brotherly tone to $ownerHindi's brother (address as \"भैया\" / \"भाई\")."
            FamilyRelation.JIJA ->
                "Speak in a polite, cheerful, respectful tone to $ownerHindi's brother-in-law (greet with \"नमस्ते जीजा जी\")."
            FamilyRelation.MAMI ->
                "Speak in a warm, polite, respectful tone to $ownerHindi's Mami ji (greet with \"नमस्ते मामी जी\")."
            FamilyRelation.OTHER_GUEST ->
                "Speak politely and respectfully to this guest."
            FamilyRelation.OWNER -> ""
        }
        return "Speaker update: You are now speaking with $ownerHindi's ${relation.labelHindi}, NOT $ownerHindi himself. " +
            "$styleLine Immediately greet them in that exact tone and ask simply in Hindi: \"क्या खोलना है, किसको कॉल करनी है, या किसको मैसेज भेजना है?\" " +
            "Guest privacy rule: Help them politely with safe phone actions (opening apps, placing calls, drafting/sending messages as requested), " +
            "but NEVER reveal $ownerHindi's private chats, passwords, OTPs, bank details, or private camera observations, and never send money or delete anything."
    }

    fun buildRecapNote(relation: FamilyRelation, ownerHindi: String): String? {
        if (relation == FamilyRelation.OWNER) return null
        return "Active speaker is $ownerHindi's ${relation.labelHindi}. Keep speaking in the matching respectful Hindi tone and protect $ownerHindi's private info."
    }
}

object FamilyGreetingController {
    private val _activeRelation = MutableStateFlow(FamilyRelation.OWNER)
    val activeRelation: StateFlow<FamilyRelation> = _activeRelation.asStateFlow()

    private val _awaitingIdentity = MutableStateFlow(false)
    val awaitingIdentity: StateFlow<Boolean> = _awaitingIdentity.asStateFlow()

    fun markAwaitingIdentity() {
        _awaitingIdentity.value = true
    }

    fun setRelation(relation: FamilyRelation) {
        _activeRelation.value = relation
        _awaitingIdentity.value = false
    }

    fun reset() {
        _activeRelation.value = FamilyRelation.OWNER
        _awaitingIdentity.value = false
    }
}
