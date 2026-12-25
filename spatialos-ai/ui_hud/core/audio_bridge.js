/**
 * audio_bridge.js — Unified device-adaptive Mic PCM (16 kHz) + VAD + Natural TTS.
 * Supports both manual Mic clicks and post-reply FOLLOWUP auto-listening.
 */
(function (global) {
  "use strict";

  const TARGET_SAMPLE_RATE = 16000;
  const VAD_RMS_THRESHOLD = 0.014;
  const SILENCE_COMMIT_MS = 950;
  const MIN_SPEECH_MS = 380;

  class SpatialAudioAdapter {
    constructor(options) {
      this.onPcmBytes = (options && options.onPcmBytes) || function () {};
      this.onVadCommit = (options && options.onVadCommit) || function () {};
      this.onTtsDone = (options && options.onTtsDone) || function () {};
      this.onMicState = (options && options.onMicState) || function () {};

      this.isRecording = false;
      this.vadCommitEnabled = false;
      this.speaking = false;
      this._speechSessionId = 0;

      this.micStream = null;
      this.audioCtx = null;
      this.processorNode = null;
      this.sourceNode = null;

      this.speechDetected = false;
      this.lastVoiceMs = 0;
      this.bufferedMs = 0;
      this.vadTimer = null;

      this._bindNativeHooks();
    }

    _bindNativeHooks() {
      global.onNativeTtsComplete = () => {
        if (!this.speaking) return;
        this.speaking = false;
        this.onTtsDone();
      };

      global.onNativeMicPcm = (b64) => {
        if (!this.isRecording || !b64) return;
        const bin = atob(b64);
        const bytes = new Uint8Array(bin.length);
        for (let i = 0; i < bin.length; i += 1) {
          bytes[i] = bin.charCodeAt(i);
        }
        if (bytes.length > 0) this._processBytes(bytes);
      };
    }

    isNativeTtsAvailable() {
      try {
        return Boolean(
          global.SpatialAudio &&
          typeof global.SpatialAudio.isTtsAvailable === "function" &&
          global.SpatialAudio.isTtsAvailable()
        );
      } catch (_e) {
        return false;
      }
    }

    isNativeMicAvailable() {
      try {
        return Boolean(
          global.SpatialAudio &&
          typeof global.SpatialAudio.isMicAvailable === "function" &&
          global.SpatialAudio.isMicAvailable()
        );
      } catch (_e) {
        return false;
      }
    }

    async startMic(options) {
      if (this.isRecording) return true;
      this.vadCommitEnabled = Boolean(options && options.vadAutoCommit);
      this._resetVad();

      if (this.isNativeMicAvailable()) {
        try {
          if (global.SpatialAudio.startMicStream()) {
            this.isRecording = true;
            if (this.vadCommitEnabled) this._startVadWatcher();
            this.onMicState(true, this.vadCommitEnabled);
            return true;
          }
        } catch (_e) {}
      }

      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        return false;
      }

      try {
        this.micStream = await navigator.mediaDevices.getUserMedia({
          audio: {
            channelCount: 1,
            sampleRate: TARGET_SAMPLE_RATE,
            echoCancellation: true,
            noiseSuppression: true,
          },
          video: false,
        });

        const AudioCtx = global.AudioContext || global.webkitAudioContext;
        this.audioCtx = new AudioCtx({ sampleRate: TARGET_SAMPLE_RATE });
        this.sourceNode = this.audioCtx.createMediaStreamSource(this.micStream);
        this.processorNode = this.audioCtx.createScriptProcessor(4096, 1, 1);

        this.processorNode.onaudioprocess = (ev) => {
          if (!this.isRecording) return;
          const float32 = ev.inputBuffer.getChannelData(0);
          const down = this._downsample(float32, this.audioCtx.sampleRate);
          const pcm = this._floatToInt16Bytes(down);
          this._processBytes(pcm);
        };

        this.sourceNode.connect(this.processorNode);
        this.processorNode.connect(this.audioCtx.destination);
        this.isRecording = true;
        if (this.vadCommitEnabled) this._startVadWatcher();
        this.onMicState(true, this.vadCommitEnabled);
        return true;
      } catch (_err) {
        this.stopMic(false);
        return false;
      }
    }

    stopMic(shouldCommit) {
      const hadSpeech = Boolean(shouldCommit && this.speechDetected && this.bufferedMs >= MIN_SPEECH_MS);
      const wasVad = this.vadCommitEnabled;
      this.isRecording = false;
      this.vadCommitEnabled = false;
      this._stopVadWatcher();

      try {
        if (global.SpatialAudio && typeof global.SpatialAudio.stopMicStream === "function") {
          global.SpatialAudio.stopMicStream();
        }
      } catch (_e) {}

      try {
        if (this.processorNode) this.processorNode.disconnect();
        if (this.sourceNode) this.sourceNode.disconnect();
        if (this.micStream) this.micStream.getTracks().forEach((t) => t.stop());
        if (this.audioCtx) this.audioCtx.close();
      } catch (_e) {}

      this.processorNode = null;
      this.sourceNode = null;
      this.micStream = null;
      this.audioCtx = null;
      this._resetVad();
      this.onMicState(false, false);

      if (hadSpeech && wasVad) {
        this.onVadCommit();
      }
    }

    speak(text) {
      this.stopSpeaking();
      const cleaned = String(text || "").replace(/\s+/g, " ").trim();
      if (!cleaned) {
        this.onTtsDone();
        return;
      }
      this.speaking = true;

      if (this.isNativeTtsAvailable()) {
        try {
          global.SpatialAudio.speak(cleaned);
          return;
        } catch (_e) {}
      }

      if (global.speechSynthesis && typeof global.SpeechSynthesisUtterance === "function") {
        const sessionId = ++this._speechSessionId;
        const chunks = this._splitSpeechChunks(cleaned, 160);
        const voices = global.speechSynthesis.getVoices() || [];
        const enVoice =
          voices.find((v) => /en/i.test(v.lang) && /natural|google|aria|guy|jenny/i.test(v.name)) ||
          voices.find((v) => /en/i.test(v.lang));

        const playNext = (idx) => {
          if (sessionId !== this._speechSessionId || !this.speaking) return;
          if (idx >= chunks.length) {
            this.speaking = false;
            this.onTtsDone();
            return;
          }
          const utter = new global.SpeechSynthesisUtterance(chunks[idx]);
          utter.rate = 0.96;
          utter.pitch = 1.0;
          if (enVoice) utter.voice = enVoice;
          utter.onend = () => playNext(idx + 1);
          utter.onerror = () => playNext(idx + 1);
          global.speechSynthesis.speak(utter);
        };

        playNext(0);
        return;
      }

      this.speaking = false;
      this.onTtsDone();
    }

    stopSpeaking() {
      this.speaking = false;
      this._speechSessionId += 1;
      try {
        if (global.SpatialAudio && typeof global.SpatialAudio.stopSpeaking === "function") {
          global.SpatialAudio.stopSpeaking();
        }
      } catch (_e) {}
      try {
        if (global.speechSynthesis) global.speechSynthesis.cancel();
      } catch (_e) {}
    }

    _splitSpeechChunks(text, maxLen) {
      const sentences = text.split(/(?<=[.!?])\s+/).filter(Boolean);
      const chunks = [];
      let current = "";
      for (const s of sentences) {
        if (current && (current.length + 1 + s.length) > maxLen) {
          chunks.push(current);
          current = s;
        } else if (s.length > maxLen) {
          if (current) {
            chunks.push(current);
            current = "";
          }
          const words = s.split(/\s+/);
          for (const w of words) {
            if (current && (current.length + 1 + w.length) > maxLen) {
              chunks.push(current);
              current = w;
            } else {
              current = current ? current + " " + w : w;
            }
          }
        } else {
          current = current ? current + " " + s : s;
        }
      }
      if (current) chunks.push(current);
      return chunks.length ? chunks : [text];
    }

    _processBytes(pcmBytes) {
      this.onPcmBytes(pcmBytes);
      const chunkMs = (pcmBytes.length / 2 / TARGET_SAMPLE_RATE) * 1000;
      this.bufferedMs += chunkMs;
      if (this._rms(pcmBytes) >= VAD_RMS_THRESHOLD) {
        this.speechDetected = true;
        this.lastVoiceMs = Date.now();
      }
    }

    _startVadWatcher() {
      this._stopVadWatcher();
      this.vadTimer = setInterval(() => {
        if (!this.isRecording || !this.vadCommitEnabled) return;
        if (
          this.speechDetected &&
          this.bufferedMs >= MIN_SPEECH_MS &&
          Date.now() - this.lastVoiceMs >= SILENCE_COMMIT_MS
        ) {
          this.stopMic(true);
        }
      }, 150);
    }

    _stopVadWatcher() {
      if (this.vadTimer) {
        clearInterval(this.vadTimer);
        this.vadTimer = null;
      }
    }

    _resetVad() {
      this.speechDetected = false;
      this.lastVoiceMs = 0;
      this.bufferedMs = 0;
    }

    _downsample(input, srcRate) {
      if (!srcRate || srcRate === TARGET_SAMPLE_RATE) return input;
      const ratio = srcRate / TARGET_SAMPLE_RATE;
      const outLen = Math.max(1, Math.round(input.length / ratio));
      const out = new Float32Array(outLen);
      for (let i = 0; i < outLen; i += 1) {
        out[i] = input[Math.min(input.length - 1, Math.floor(i * ratio))];
      }
      return out;
    }

    _floatToInt16Bytes(float32) {
      const buf = new Int16Array(float32.length);
      for (let i = 0; i < float32.length; i += 1) {
        const clamped = Math.max(-1, Math.min(1, float32[i]));
        buf[i] = clamped < 0 ? clamped * 0x8000 : clamped * 0x7fff;
      }
      return new Uint8Array(buf.buffer);
    }

    _rms(pcmBytes) {
      const view = new Int16Array(pcmBytes.buffer, pcmBytes.byteOffset, Math.floor(pcmBytes.byteLength / 2));
      if (!view.length) return 0;
      let sum = 0;
      for (let i = 0; i < view.length; i += 1) {
        const s = view[i] / 32768;
        sum += s * s;
      }
      return Math.sqrt(sum / view.length);
    }
  }

  global.SpatialAudioAdapter = SpatialAudioAdapter;
})(window);
