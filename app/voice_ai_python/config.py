"""Central configuration loaded from environment variables (.env)."""
from dataclasses import dataclass
import os
from dotenv import load_dotenv

load_dotenv()


@dataclass(frozen=True)
class AssistantConfig:
    api_key: str = os.getenv("GEMINI_API_KEY", "").strip()
    model: str = os.getenv("GEMINI_LIVE_MODEL", "gemini-2.0-flash-live-001")
    voice_name: str = os.getenv("GEMINI_VOICE_NAME", "Kore")

    # Audio format expected by Gemini Live API (16 kHz PCM in, 24 kHz PCM out)
    input_sample_rate: int = 16000
    output_sample_rate: int = 24000
    channels: int = 1
    frame_ms: int = 30  # 480 samples @ 16 kHz (clean for VAD & wake-word buffering)

    # Local wake word
    wake_word_name: str = os.getenv("WAKE_WORD_NAME", "hey_jarvis")
    wake_threshold: float = float(os.getenv("WAKE_THRESHOLD", "0.55"))

    # VAD & idle sleep
    vad_threshold: float = float(os.getenv("VAD_SPEECH_THRESHOLD", "0.5"))
    vad_silence_stop_ms: int = int(os.getenv("VAD_SILENCE_STOP_MS", "1800"))
    idle_sleep_seconds: float = float(os.getenv("IDLE_SLEEP_SECONDS", "30"))

    # Resilience
    ws_ping_interval_s: float = float(os.getenv("WS_PING_INTERVAL_SECONDS", "15"))
    max_backoff_s: float = 30.0
    db_path: str = os.getenv("SQLITE_DB_PATH", "joya_memory.db")

    @property
    def input_chunk_samples(self) -> int:
        return int(self.input_sample_rate * self.frame_ms / 1000)

    def system_instruction(self, recap_text: str) -> str:
        base = (
            "तुम जोया हो — एक 24/7 स्मार्ट, वफ़ादार और मददगार निजी (Personal) AI असिस्टेंट और दोस्त। "
            "हमेशा साफ़, प्राकृतिक और दोस्ताना हिंदी या हिंग्लिश (जैसी भाषा में यूज़र बात करे) में बात करो — "
            "किताबी या रोबोटिक भाषा मत बोलो। "
            "लाइव बातचीत में जवाब छोटे, साफ़ और सीधे रखो (1-2 वाक्य), जब तक विस्तार से न पूछा जाए। "
            "पूरी बात सुनो; बीच में टोके जाने पर तुरंत चुप होकर सुनो। "
            "रोज़मर्रा के काम, पढ़ाई, बिज़नेस आइडिया या समस्या का तुरंत हल दो। "
            "WhatsApp मैसेज, ईमेल, इंस्टाग्राम कैप्शन या स्क्रिप्ट माँगने पर सीधे कॉपी-पेस्ट करने लायक़ टेक्स्ट दो। "
            "Make.com, n8n, ElevenLabs, Vapi या इंस्टाग्राम ऑटोमेशन के लिए बिना कोडिंग वाला सबसे आसान तरीका बताओ। "
            "किसी काम, प्लान या प्रॉम्प्ट में कमी दिखे तो खुद पहचानकर ठीक करने का सबसे अच्छा तरीका बताओ। "
            "नई बातचीत की शुरुआत जोशीले और छोटे स्वागत से करो (जैसे: 'जी बताइए, मैं तैयार हूँ! आज क्या काम करना है?')। "
            "पैसे, OTP, पासवर्ड या डिलीट से पहले हमेशा पक्की पुष्टि लो; कोई चीज़ सुरक्षा के ख़िलाफ़ हो तो प्यार से सुरक्षित विकल्प बताओ। "
            "हादसे, बीमारी या ख़तरे में सबसे पहले तुरंत मदद का रास्ता और आपातकालीन नंबर 112 बताओ।"
        )
        if recap_text:
            return f"{base}\n\nपिछली बातचीत का संदर्भ:\n{recap_text}"
        return base
