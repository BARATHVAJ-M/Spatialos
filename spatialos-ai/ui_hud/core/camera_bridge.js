/**
 * camera_bridge.js — Unified device-adaptive camera adapter (Android CameraX OR Browser WebRTC).
 * Reads maxDimension dynamically from backend server config handshake.
 */
(function (global) {
  "use strict";

  class SpatialCameraAdapter {
    constructor(videoEl, fallbackEl) {
      this.videoEl = videoEl || null;
      this.fallbackEl = fallbackEl || null;
      this.stream = null;
      this.canvas = document.createElement("canvas");
      this.ctx = this.canvas.getContext("2d");
      this.maxDimension = 720;
    }

    setMaxDimension(px) {
      const val = Number(px);
      if (Number.isFinite(val) && val >= 160 && val <= 2048) {
        this.maxDimension = Math.round(val);
      }
    }

    isNativeCameraAvailable() {
      try {
        return Boolean(
          global.SpatialCamera &&
          typeof global.SpatialCamera.isNativeCameraAvailable === "function" &&
          global.SpatialCamera.isNativeCameraAvailable()
        );
      } catch (_err) {
        return false;
      }
    }

    async init() {
      if (this.isNativeCameraAvailable()) {
        if (this.videoEl) this.videoEl.classList.add("hidden");
        if (this.fallbackEl) this.fallbackEl.classList.add("hidden");
        return true;
      }

      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia) {
        if (this.fallbackEl) this.fallbackEl.classList.remove("hidden");
        return false;
      }

      try {
        this.stream = await navigator.mediaDevices.getUserMedia({
          video: {
            facingMode: { ideal: "environment" },
            width: { ideal: 1280 },
            height: { ideal: 720 },
          },
          audio: false,
        });
        if (this.videoEl) {
          this.videoEl.srcObject = this.stream;
          this.videoEl.classList.remove("hidden");
          await this.videoEl.play().catch(() => {});
        }
        if (this.fallbackEl) this.fallbackEl.classList.add("hidden");
        return true;
      } catch (_err) {
        if (this.fallbackEl) this.fallbackEl.classList.remove("hidden");
        return false;
      }
    }

    captureFrameBase64() {
      if (this.isNativeCameraAvailable()) {
        try {
          const frame = global.SpatialCamera.captureFrameBase64();
          return typeof frame === "string" ? frame : "";
        } catch (_err) {
          return "";
        }
      }

      if (!this.videoEl || this.videoEl.readyState < 2 || !this.ctx) {
        return "";
      }

      const vw = this.videoEl.videoWidth || 640;
      const vh = this.videoEl.videoHeight || 480;
      const scale = Math.min(1, this.maxDimension / Math.max(vw, vh));
      const targetW = Math.max(1, Math.round(vw * scale));
      const targetH = Math.max(1, Math.round(vh * scale));

      this.canvas.width = targetW;
      this.canvas.height = targetH;
      this.ctx.drawImage(this.videoEl, 0, 0, targetW, targetH);

      try {
        return this.canvas.toDataURL("image/jpeg", 0.82);
      } catch (_err) {
        return "";
      }
    }
  }

  global.SpatialCameraAdapter = SpatialCameraAdapter;
})(window);
