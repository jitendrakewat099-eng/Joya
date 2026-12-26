"""Full-duplex audio I/O with Silero VAD, playback barge-in queue, and AEC gating hook."""
import queue
import threading
import time
from typing import Optional
import numpy as np

try:
    import pyaudio
except ImportError:  # Allows syntax check / headless inspection
    pyaudio = None

try:
    import torch
    from silero_vad import load_silero_vad
except ImportError:
    torch = None
    load_silero_vad = None


class SileroVadDetector:
    """Thin wrapper over Silero VAD expecting 16 kHz mono int16 PCM frames."""

    def __init__(self, threshold: float = 0.5, sample_rate: int = 16000) -> None:
        self.threshold = threshold
        self.sample_rate = sample_rate
        self._model = load_silero_vad() if load_silero_vad is not None else None

    def speech_probability(self, pcm_int16: bytes) -> float:
        audio = np.frombuffer(pcm_int16, dtype=np.int16).astype(np.float32) / 32768.0
        if audio.size == 0:
            return 0.0
        if self._model is not None and torch is not None:
            # Silero expects 512 samples @ 16 kHz; slice or pad cleanly.
            window = audio[-512:] if audio.size >= 512 else np.pad(audio, (0, 512 - audio.size))
            with torch.no_grad():
                return float(self._model(torch.from_numpy(window), self.sample_rate).item())
        # Fallback RMS energy heuristic if Silero isn't installed yet.
        rms = float(np.sqrt(np.mean(audio * audio)))
        return min(1.0, rms * 10.0)

    def is_speech(self, pcm_int16: bytes) -> bool:
        return self.speech_probability(pcm_int16) >= self.threshold


class DuplexAudioEngine:
    """
    Full-duplex mic/speaker engine with:
    - Non-blocking playback queue that clears instantaneously on barge-in.
    - Simple double-talk/echo energy suppression gate when OS/hardware AEC is absent.
      NOTE: For speakerphone rooms, enable PipeWire/PulseAudio module-echo-cancel (Linux),
      VoiceProcessingIO (macOS/iOS), or Android AcousticEchoCanceler for true hardware AEC.
    """

    def __init__(self, input_rate: int = 16000, output_rate: int = 24000, chunk_samples: int = 480) -> None:
        if pyaudio is None:
            raise RuntimeError("PyAudio is required for live audio capture/playback.")
        self.input_rate = input_rate
        self.output_rate = output_rate
        self.chunk_samples = chunk_samples
        self._pa = pyaudio.PyAudio()
        self._in_stream = None
        self._out_stream = None
        self._out_queue: "queue.Queue[bytes]" = queue.Queue(maxsize=200)
        self._running = False
        self._speaker_active_until = 0.0
        self._speaker_thread: Optional[threading.Thread] = None

    @property
    def is_ai_speaking(self) -> bool:
        return (not self._out_queue.empty()) or (time.monotonic() < self._speaker_active_until)

    def start(self) -> None:
        self._running = True
        self._in_stream = self._pa.open(
            format=pyaudio.paInt16,
            channels=1,
            rate=self.input_rate,
            input=True,
            frames_per_buffer=self.chunk_samples,
        )
        self._out_stream = self._pa.open(
            format=pyaudio.paInt16,
            channels=1,
            rate=self.output_rate,
            output=True,
            frames_per_buffer=960,
        )
        self._speaker_thread = threading.Thread(target=self._playback_loop, daemon=True)
        self._speaker_thread.start()

    def _playback_loop(self) -> None:
        while self._running:
            try:
                chunk = self._out_queue.get(timeout=0.05)
            except queue.Empty:
                continue
            if self._out_stream is not None:
                duration_s = (len(chunk) / 2.0) / self.output_rate
                self._speaker_active_until = time.monotonic() + duration_s + 0.08
                self._out_stream.write(chunk)

    def read_mic_frame(self) -> bytes:
        assert self._in_stream is not None
        return self._in_stream.read(self.chunk_samples, exception_on_overflow=False)

    def enqueue_tts_pcm(self, pcm_24k: bytes) -> None:
        try:
            self._out_queue.put_nowait(pcm_24k)
        except queue.Full:
            pass

    def flush_playback_for_barge_in(self) -> None:
        """Immediately drops all queued AI audio when user interrupts."""
        while True:
            try:
                self._out_queue.get_nowait()
            except queue.Empty:
                break
        self._speaker_active_until = 0.0

    def close(self) -> None:
        self._running = False
        if self._speaker_thread is not None:
            self._speaker_thread.join(timeout=1.0)
        for stream in (self._in_stream, self._out_stream):
            if stream is not None:
                try:
                    stream.stop_stream()
                    stream.close()
                except Exception:
                    pass
        self._pa.terminate()
