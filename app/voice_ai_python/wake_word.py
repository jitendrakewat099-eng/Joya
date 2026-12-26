"""Local, zero-API-cost wake-word detector using OpenWakeWord."""
import logging
import numpy as np

try:
    from openwakeword.model import Model as WakeWordModel
except ImportError:
    WakeWordModel = None

log = logging.getLogger("joya.wake")


class LocalWakeWordDetector:
    """Listens completely offline in standby mode; connects Gemini Live only on wake word."""

    def __init__(self, wake_word_name: str = "hey_jarvis", threshold: float = 0.55) -> None:
        self.wake_word_name = wake_word_name
        self.threshold = threshold
        self._model = WakeWordModel(wakeword_models=[wake_word_name]) if WakeWordModel is not None else None
        if self._model is None:
            log.warning("openwakeword is not installed; wake-word detection is disabled.")

    def process_frame(self, pcm_int16: bytes) -> bool:
        if self._model is None:
            return False
        samples = np.frombuffer(pcm_int16, dtype=np.int16)
        scores = self._model.predict(samples)
        score = float(scores.get(self.wake_word_name, 0.0))
        if score >= self.threshold:
            self._model.reset()
            return True
        return False
