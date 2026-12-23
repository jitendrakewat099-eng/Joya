package com.Lia.assistant.voice

import java.util.Locale

enum class CameraVoiceCommand {
    OFF,
    ON,
    FRONT,
    BACK,
    ZOOM_IN,
    ZOOM_OUT,
    TAKE_PHOTO,
    START_VIDEO,
    STOP_VIDEO
}

/**
 * Pure-Kotlin parser for Hindi, Hinglish, and English live camera & capture commands.
 */
object CameraCommandParser {
    fun parse(rawText: String): CameraVoiceCommand? {
        val text = normalize(rawText)
        if (text.isEmpty()) return null

        val stopVideoPhrases = listOf(
            "वीडियो रोक", "वीडियो बंद", "रिकॉर्डिंग रोक", "रिकॉर्डिंग बंद",
            "video rok", "video band", "recording rok", "recording band",
            "stop video", "stop recording", "end recording"
        )
        if (stopVideoPhrases.any { text.contains(it) }) return CameraVoiceCommand.STOP_VIDEO

        val startVideoPhrases = listOf(
            "वीडियो बना", "वीडियो रिकॉर्ड", "वीडियो चालू", "वीडियो शुरू",
            "रिकॉर्डिंग शुरू", "रिकॉर्डिंग चालू",
            "video bana", "video record", "video chalu", "video shuru",
            "recording shuru", "start video", "record video", "start recording"
        )
        if (startVideoPhrases.any { text.contains(it) }) return CameraVoiceCommand.START_VIDEO

        val photoPhrases = listOf(
            "फोटो खींच", "फ़ोटो खींच", "फोटो ले", "फ़ोटो ले", "फोटो क्लिक", "फ़ोटो क्लिक",
            "तस्वीर खींच", "तस्वीर ले", "सेल्फी ले", "सेल्फ़ी ले", "पिक्चर ले",
            "photo khinch", "photo khich", "photo le", "photo click", "selfie le",
            "take photo", "take a photo", "take picture", "click photo", "capture photo",
            "snap a photo", "take a selfie"
        )
        if (photoPhrases.any { text.contains(it) }) return CameraVoiceCommand.TAKE_PHOTO

        val zoomOutPhrases = listOf(
            "ज़ूम आउट", "जूम आउट", "ज़ूम कम", "जूम कम", "ज़ूम घटाओ", "जूम घटाओ",
            "zoom out", "zoom kam", "zoom ghatao", "zoom back"
        )
        if (zoomOutPhrases.any { text.contains(it) }) return CameraVoiceCommand.ZOOM_OUT

        val zoomInPhrases = listOf(
            "ज़ूम इन", "जूम इन", "ज़ूम बढ़ाओ", "जूम बढ़ाओ", "ज़ूम करो", "जूम करो",
            "zoom in", "zoom badhao", "zoom karo", "zoom closer"
        )
        if (zoomInPhrases.any { text.contains(it) }) return CameraVoiceCommand.ZOOM_IN

        val offPhrases = listOf(
            "कैमरा देखना बंद", "कैमरा बंद", "देखना बंद", "कैमरा ऑफ", "मत देखो",
            "camera band", "camera off", "stop camera", "turn off camera", "close camera",
            "stop looking", "don't look", "dont look", "do not look", "mat dekho"
        )
        if (offPhrases.any { text.contains(it) }) return CameraVoiceCommand.OFF

        val backPhrases = listOf(
            "पीछे वाला कैमरा", "पीछे का कैमरा", "बैक कैमरा", "पिछला कैमरा",
            "back camera", "rear camera", "piche wala camera", "peeche wala camera", "piche ka camera"
        )
        if (backPhrases.any { text.contains(it) }) return CameraVoiceCommand.BACK

        val frontPhrases = listOf(
            "आगे वाला कैमरा", "आगे का कैमरा", "फ्रंट कैमरा", "फ़्रंट कैमरा",
            "सेल्फी कैमरा", "सेल्फ़ी कैमरा", "front camera", "selfie camera",
            "aage wala camera", "aage ka camera"
        )
        if (frontPhrases.any { text.contains(it) }) return CameraVoiceCommand.FRONT

        val onPhrases = listOf(
            "कैमरा चालू", "कैमरा ऑन", "कैमरा खोलो", "कैमरे से देखो",
            "camera chalu", "camera on", "start camera", "turn on camera", "open camera",
            "look at me", "start looking"
        )
        if (onPhrases.any { text.contains(it) }) return CameraVoiceCommand.ON

        return null
    }

    /**
     * Matches bare "रोक दो" / "stop" used to stop active background video recording without stopping voice chat.
     */
    fun isBareStopCommand(rawText: String): Boolean {
        val text = normalize(rawText)
        if (text.isEmpty()) return false
        return text == "रोक दो" || text == "रोको" || text == "बंद करो" ||
            text == "rok do" || text == "roko" || text == "band karo" ||
            text == "stop" || text == "stop it"
    }

    private fun normalize(rawText: String): String =
        rawText.trim().lowercase(Locale.ROOT)
            .replace(Regex("[?.,!।\"'():;]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
}
