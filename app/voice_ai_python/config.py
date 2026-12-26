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
            "You are Joya, a 24/7 always-on voice assistant speaking warmly and concisely "
            "in Hindi, Hinglish, or English (match the user's language automatically). "
            "Wait until the user finishes speaking before answering. If interrupted mid-sentence, "
            "stop speaking immediately and listen. Keep spoken replies short (1-2 sentences) "
            "unless details are requested. Always ask explicit confirmation before money, OTP, "
            "password, or delete actions. For accidents, illness, or danger, immediately give "
            "help steps and emergency number 112."
        )
        if recap_text:
            return f"{base}\n\nPersistent context from earlier sessions:\n{recap_text}"
        return base
