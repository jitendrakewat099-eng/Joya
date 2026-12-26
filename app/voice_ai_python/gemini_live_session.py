"""Gemini Multimodal Live API session with keepalive, barge-in, auto-sleep, and reconnect."""
import asyncio
import logging
import time
from google import genai
from google.genai import types

from audio_io import DuplexAudioEngine, SileroVadDetector
from config import AssistantConfig
from memory_store import MemoryStore

log = logging.getLogger("joya.live")


class GeminiLiveSessionRunner:
    def __init__(
        self,
        cfg: AssistantConfig,
        audio: DuplexAudioEngine,
        vad: SileroVadDetector,
        memory: MemoryStore,
    ) -> None:
        self.cfg = cfg
        self.audio = audio
        self.vad = vad
        self.memory = memory
        self._client = genai.Client(api_key=cfg.api_key, http_options={"api_version": "v1alpha"})

    async def run_until_idle_sleep(self) -> None:
        """Runs a Live API session with auto-reconnect until idle timeout triggers Sleep."""
        attempt = 0
        last_activity_ts = time.monotonic()

        while True:
            if time.monotonic() - last_activity_ts >= self.cfg.idle_sleep_seconds:
                log.info("Idle timeout (%.0fs) reached -> returning to Sleep/Standby.", self.cfg.idle_sleep_seconds)
                return

            recap = self.memory.build_recap(max_turns=8)
            live_cfg = types.LiveConnectConfig(
                response_modalities=[types.Modality.AUDIO],
                system_instruction=types.Content(
                    parts=[types.Part(text=self.cfg.system_instruction(recap))]
                ),
                speech_config=types.SpeechConfig(
                    voice_config=types.VoiceConfig(
                        prebuilt_voice_config=types.PrebuiltVoiceConfig(voice_name=self.cfg.voice_name)
                    )
                ),
                input_audio_transcription=types.AudioTranscriptionConfig(),
                output_audio_transcription=types.AudioTranscriptionConfig(),
            )

            try:
                async with self._client.aio.live.connect(model=self.cfg.model, config=live_cfg) as session:
                    log.info("Connected to Gemini Live API (%s).", self.cfg.model)
                    attempt = 0

                    async def send_mic_loop() -> None:
                        nonlocal last_activity_ts
                        while True:
                            frame = await asyncio.to_thread(self.audio.read_mic_frame)
                            prob = self.vad.speech_probability(frame)
                            if prob >= self.cfg.vad_threshold:
                                last_activity_ts = time.monotonic()
                                # Barge-in: if user starts talking while AI audio is playing,
                                # drop speaker queue immediately so the AI stops mid-sentence.
                                if self.audio.is_ai_speaking and prob >= max(0.65, self.cfg.vad_threshold + 0.1):
                                    self.audio.flush_playback_for_barge_in()
                                    log.info("Barge-in detected -> playback flushed.")

                            if time.monotonic() - last_activity_ts >= self.cfg.idle_sleep_seconds:
                                return

                            await session.send_realtime_input(
                                audio=types.Blob(data=frame, mime_type="audio/pcm;rate=16000")
                            )

                    async def receive_ai_loop() -> None:
                        nonlocal last_activity_ts
                        user_buf = []
                        text_buf = []
                        async for response in session.receive():
                            server = response.server_content
                            if server is None:
                                continue
                            if server.interrupted:
                                self.audio.flush_playback_for_barge_in()
                            in_tx = getattr(server, "input_transcription", None)
                            if in_tx and getattr(in_tx, "text", None):
                                user_buf.append(in_tx.text)
                            out_tx = getattr(server, "output_transcription", None)
                            if out_tx and getattr(out_tx, "text", None):
                                text_buf.append(out_tx.text)
                            if server.model_turn:
                                for part in server.model_turn.parts:
                                    if part.inline_data and part.inline_data.data:
                                        self.audio.enqueue_tts_pcm(part.inline_data.data)
                                        last_activity_ts = time.monotonic()
                                    if part.text:
                                        text_buf.append(part.text)
                            if server.turn_complete:
                                if user_buf:
                                    self.memory.save_turn("user", "".join(user_buf))
                                    user_buf.clear()
                                if text_buf:
                                    self.memory.save_turn("assistant", "".join(text_buf))
                                    text_buf.clear()

                    send_task = asyncio.create_task(send_mic_loop())
                    recv_task = asyncio.create_task(receive_ai_loop())
                    done, pending = await asyncio.wait(
                        {send_task, recv_task}, return_when=asyncio.FIRST_COMPLETED
                    )
                    for task in pending:
                        task.cancel()
                    if pending:
                        await asyncio.gather(*pending, return_exceptions=True)
                    for task in done:
                        exc = task.exception()
                        if exc is not None:
                            raise exc
                    # Clean exit due to idle timeout
                    if time.monotonic() - last_activity_ts >= self.cfg.idle_sleep_seconds:
                        return

            except asyncio.CancelledError:
                raise
            except Exception as err:
                attempt += 1
                msg = str(err).lower()
                is_rate_limit = "429" in msg or "quota" in msg or "rate" in msg
                backoff = min((2 ** min(attempt, 5)) * (2.0 if is_rate_limit else 1.0), self.cfg.max_backoff_s)
                log.warning("Live session dropped (%s). Reconnecting silently in %.1fs...", err, backoff)
                await asyncio.sleep(backoff)
