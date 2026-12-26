"""24/7 Supervisor: Sleep (offline wake word) <-> Active Gemini Live Session."""
import asyncio
import logging
import sys

from audio_io import DuplexAudioEngine, SileroVadDetector
from config import AssistantConfig
from gemini_live_session import GeminiLiveSessionRunner
from memory_store import MemoryStore
from wake_word import LocalWakeWordDetector

logging.basicConfig(
    level=logging.INFO,
    format="%(asctime)s [%(levelname)s] %(name)s: %(message)s",
)
log = logging.getLogger("joya.main")


async def run_forever() -> None:
    cfg = AssistantConfig()
    if not cfg.api_key or cfg.api_key == "your_gemini_api_key_here":
        log.error("Set GEMINI_API_KEY in .env before starting.")
        sys.exit(1)

    memory = MemoryStore(cfg.db_path)
    vad = SileroVadDetector(threshold=cfg.vad_threshold, sample_rate=cfg.input_sample_rate)
    wake = LocalWakeWordDetector(wake_word_name=cfg.wake_word_name, threshold=cfg.wake_threshold)
    audio = DuplexAudioEngine(
        input_rate=cfg.input_sample_rate,
        output_rate=cfg.output_sample_rate,
        chunk_samples=cfg.input_chunk_samples,
    )
    runner = GeminiLiveSessionRunner(cfg=cfg, audio=audio, vad=vad, memory=memory)

    audio.start()
    log.info("24/7 standby active. Say wake word '%s' to connect.", cfg.wake_word_name)

    try:
        while True:
            try:
                frame = await asyncio.to_thread(audio.read_mic_frame)
                if wake.process_frame(frame):
                    log.info("Wake word detected -> opening Gemini Live session.")
                    await runner.run_until_idle_sleep()
                    log.info("Back in offline standby mode.")
            except Exception as err:
                log.exception("Recoverable loop error: %s. Continuing 24/7...", err)
                await asyncio.sleep(1.5)
    finally:
        audio.close()


if __name__ == "__main__":
    try:
        asyncio.run(run_forever())
    except KeyboardInterrupt:
        log.info("Stopped cleanly by user.")
