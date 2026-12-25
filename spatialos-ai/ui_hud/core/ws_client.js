/**
 * ws_client.js — Reusable WebSocket transport with handshake config & reconnect.
 */
(function (global) {
  "use strict";

  class SpatialWsClient {
    constructor(options) {
      this.deviceId = (options && options.deviceId) || "default";
      this.onOpen = (options && options.onOpen) || function () {};
      this.onClose = (options && options.onClose) || function () {};
      this.onEvent = (options && options.onEvent) || function () {};
      this.ws = null;
      this.pingTimer = null;
      this.reconnectTimer = null;
    }

    connect() {
      if (this.reconnectTimer) {
        clearTimeout(this.reconnectTimer);
        this.reconnectTimer = null;
      }
      const proto = global.location.protocol === "https:" ? "wss:" : "ws:";
      const url = `${proto}//${global.location.host}/ws/live-hud?device_id=${encodeURIComponent(this.deviceId)}`;
      this.ws = new WebSocket(url);
      this.ws.binaryType = "arraybuffer";

      this.ws.onopen = () => {
        this._startPing();
        this.onOpen();
      };

      this.ws.onmessage = (ev) => {
        if (typeof ev.data !== "string") return;
        try {
          const parsed = JSON.parse(ev.data);
          this.onEvent(parsed);
        } catch (_e) {}
      };

      this.ws.onclose = () => {
        this._stopPing();
        this.onClose();
        this.reconnectTimer = setTimeout(() => this.connect(), 1800);
      };

      this.ws.onerror = () => {
        try {
          this.ws.close();
        } catch (_e) {}
      };
    }

    isOpen() {
      return Boolean(this.ws && this.ws.readyState === WebSocket.OPEN);
    }

    sendJson(obj) {
      if (!this.isOpen()) return false;
      this.ws.send(JSON.stringify(obj));
      return true;
    }

    sendBinary(bytes) {
      if (!this.isOpen()) return false;
      this.ws.send(bytes);
      return true;
    }

    _startPing() {
      this._stopPing();
      this.pingTimer = setInterval(() => {
        this.sendJson({ type: "ping" });
      }, 15000);
    }

    _stopPing() {
      if (this.pingTimer) {
        clearInterval(this.pingTimer);
        this.pingTimer = null;
      }
    }
  }

  global.SpatialWsClient = SpatialWsClient;
})(window);
