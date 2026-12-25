/**
 * hud_app.js — Unified Multi-Device HUD Application Controller.
 * Shared across Desktop Browser (/laptop/), Android XR WebView (/), and Future Wearables.
 */
(function (global) {
  "use strict";

  function boot(options) {
    const deviceId = (options && options.deviceId) || "default";

    const dom = {
      statusDot: document.getElementById("status-dot"),
      statusText: document.getElementById("status-text"),
      btnToggleMedia: document.getElementById("btn-toggle-media"),
      btnToggleChat: document.getElementById("btn-toggle-chat"),
      btnToggleAutoListen: document.getElementById("btn-toggle-autolisten"),

      mediaCard: document.getElementById("media-card"),
      chatCard: document.getElementById("chat-card"),
      btnHideMedia: document.getElementById("btn-hide-media"),
      btnHideChat: document.getElementById("btn-hide-chat"),
      btnPrevMedia: document.getElementById("btn-prev-media"),
      btnNextMedia: document.getElementById("btn-next-media"),
      btnPrevChat: document.getElementById("btn-prev-chat"),
      btnNewChat: document.getElementById("btn-new-chat"),

      chatMessages: document.getElementById("chat-messages"),
      mediaGallery: document.getElementById("media-gallery"),
      mediaBadge: document.getElementById("media-badge"),
      listenTimerBadge: document.getElementById("listen-timer-badge"),
      thinkingRow: document.getElementById("thinking-row"),
      thinkingLabel: document.getElementById("thinking-label"),

      capturedPreviewBar: document.getElementById("captured-preview-bar"),
      capturedThumb: document.getElementById("captured-thumb"),
      btnRetake: document.getElementById("btn-retake"),
      btnClearAnchor: document.getElementById("btn-clear-anchor"),

      btnCapture: document.getElementById("btn-capture"),
      btnCaptureSave: document.getElementById("btn-capture-save"),
      uploadInput: document.getElementById("upload-input"),
      vaultUploadInput: document.getElementById("vault-upload-input"),
      queryForm: document.getElementById("query-form"),
      queryInput: document.getElementById("query-input"),
      btnMic: document.getElementById("btn-mic"),
      micLabel: document.getElementById("mic-label"),
      voiceCountdownBadge: document.getElementById("voice-countdown-badge"),
      filterPills: Array.from(document.querySelectorAll(".filter-pill")),
    };

    const camera = new global.SpatialCameraAdapter(
      document.getElementById("camera-video"),
      document.getElementById("camera-fallback")
    );

    let wsClient = null;
    let audio = null;
    let anchoredFrameB64 = null;
    let hasPriorAssistantReply = false;
    let allMediaItems = [];
    let savedCaptureItems = [];
    let activeMediaFilter = "all";
    let activeMediaIdx = 0;

    let mediaOpen = false;
    let chatOpen = false;
    let autoListenEnabled = true;
    let lastReplyTriggeredByVoice = false;

    let voiceCountdownTimer = null;
    let voiceCountdownSec = 0;
    let voiceCountdownFollowup = false;
    let voiceAutoSendDurationSec = 5;
    let pendingUserQueryText = null;

    function setStatus(stateName, label) {
      if (dom.statusDot) dom.statusDot.className = "status-dot " + (stateName || "sleeping").toLowerCase();
      if (dom.statusText) dom.statusText.textContent = label || stateName || "Ready";
    }

    function syncToggles() {
      dom.mediaCard.classList.toggle("hidden", !mediaOpen);
      dom.chatCard.classList.toggle("hidden", !chatOpen);

      dom.btnToggleMedia.classList.toggle("active", mediaOpen);
      dom.btnToggleMedia.textContent = mediaOpen ? "Media: ON" : "Media: OFF";
      dom.btnToggleMedia.setAttribute("aria-pressed", String(mediaOpen));

      dom.btnToggleChat.classList.toggle("active", chatOpen);
      dom.btnToggleChat.textContent = chatOpen ? "Chat: ON" : "Chat: OFF";
      dom.btnToggleChat.setAttribute("aria-pressed", String(chatOpen));

      if (dom.btnToggleAutoListen) {
        dom.btnToggleAutoListen.classList.toggle("active", autoListenEnabled);
        dom.btnToggleAutoListen.textContent = autoListenEnabled ? "Auto-Listen: ON" : "Auto-Listen: OFF";
        dom.btnToggleAutoListen.setAttribute("aria-pressed", String(autoListenEnabled));
      }
    }

    function openMediaPanel() { mediaOpen = true; syncToggles(); }
    function hideMediaPanel() { mediaOpen = false; syncToggles(); }
    function openChatPanel() { chatOpen = true; syncToggles(); }
    function hideChatPanel() { chatOpen = false; syncToggles(); }

    function showThinking(show, text) {
      dom.thinkingRow.classList.toggle("hidden", !show);
      if (text) dom.thinkingLabel.textContent = text;
    }

    function cancelVoiceAutoSend() {
      if (voiceCountdownTimer) {
        clearInterval(voiceCountdownTimer);
        voiceCountdownTimer = null;
      }
      voiceCountdownSec = 0;
      dom.voiceCountdownBadge.classList.add("hidden");
    }

    function startVoiceAutoSend(text, isFollowup) {
      cancelVoiceAutoSend();
      dom.queryInput.value = text;
      dom.queryInput.focus();
      voiceCountdownFollowup = Boolean(isFollowup);
      voiceCountdownSec = Math.max(1, Math.round(voiceAutoSendDurationSec));
      dom.voiceCountdownBadge.textContent = voiceCountdownSec + "s";
      dom.voiceCountdownBadge.classList.remove("hidden");

      voiceCountdownTimer = setInterval(() => {
        voiceCountdownSec -= 1;
        if (voiceCountdownSec <= 0) {
          const finalText = dom.queryInput.value.trim();
          cancelVoiceAutoSend();
          if (finalText) {
            lastReplyTriggeredByVoice = true;
            sendQuery(finalText, voiceCountdownFollowup);
            dom.queryInput.value = "";
          }
          return;
        }
        dom.voiceCountdownBadge.textContent = voiceCountdownSec + "s";
      }, 1000);
    }

    function setAnchoredFrame(b64, shouldOpenMedia) {
      anchoredFrameB64 = b64 || null;
      if (anchoredFrameB64) {
        dom.capturedThumb.src = anchoredFrameB64.startsWith("data:")
          ? anchoredFrameB64
          : "data:image/jpeg;base64," + anchoredFrameB64;
        dom.capturedPreviewBar.classList.remove("hidden");
        dom.queryInput.placeholder = "Ask about captured view, or say 'new chat'...";
        if (shouldOpenMedia) openMediaPanel();
      } else {
        dom.capturedThumb.removeAttribute("src");
        dom.capturedPreviewBar.classList.add("hidden");
        dom.queryInput.placeholder = "Ask about this view, or say 'open media', 'hide chat', 'new chat'...";
      }
    }

    function addBubble(role, text) {
      openChatPanel();
      const div = document.createElement("div");
      div.className = "bubble " + role;
      div.textContent = text;
      dom.chatMessages.appendChild(div);
      dom.chatMessages.scrollTop = dom.chatMessages.scrollHeight;
    }

    function getVisibleMediaList() {
      if (activeMediaFilter === "captures") return savedCaptureItems;
      if (activeMediaFilter === "all") return allMediaItems;
      return allMediaItems.filter((item) => item.kind === activeMediaFilter);
    }

    function renderMedia(items, focusIndex) {
      if (Array.isArray(items)) {
        allMediaItems = items;
      }
      const list = getVisibleMediaList();
      const totalCount = allMediaItems.length + savedCaptureItems.length;
      dom.mediaBadge.textContent = String(totalCount);
      dom.mediaBadge.classList.toggle("hidden", totalCount === 0);

      if (typeof focusIndex === "number") activeMediaIdx = focusIndex;
      activeMediaIdx = list.length > 0 ? ((activeMediaIdx % list.length) + list.length) % list.length : 0;

      dom.mediaGallery.innerHTML = "";
      if (!list.length) {
        const empty = document.createElement("div");
        empty.className = "empty-note";
        empty.textContent =
          activeMediaFilter === "captures"
            ? "No saved captures yet. Click Save or say 'capture and save'."
            : anchoredFrameB64
              ? "Captured view is ready above. Ask for a diagram or guide anytime."
              : "Captured views, saved photos & visual guides appear here.";
        dom.mediaGallery.appendChild(empty);
        return;
      }

      list.forEach((item, idx) => {
        const wrap = document.createElement("div");
        wrap.className = "media-item" + (idx === activeMediaIdx ? " active-item" : "");
        if (item.kind === "video") {
          const vid = document.createElement("video");
          vid.src = item.url;
          vid.controls = true;
          vid.autoplay = true;
          vid.muted = true;
          vid.loop = true;
          vid.playsInline = true;
          wrap.appendChild(vid);
        } else {
          const img = document.createElement("img");
          img.src = item.url;
          img.alt = item.caption || item.filename || "SpatialOS media";
          wrap.appendChild(img);
        }
        const captionText = item.caption || item.filename || "";
        if (captionText) {
          const cap = document.createElement("div");
          cap.className = "media-caption";
          cap.textContent = captionText;
          wrap.appendChild(cap);
        }
        dom.mediaGallery.appendChild(wrap);
        if (idx === activeMediaIdx) {
          wrap.scrollIntoView({ block: "nearest", behavior: "smooth" });
        }
      });
    }

    async function refreshSavedCaptures() {
      try {
        const res = await fetch(`/api/captures?device_id=${encodeURIComponent(deviceId)}&limit=30`);
        if (!res.ok) return;
        const body = await res.json();
        const rows = Array.isArray(body.items) ? body.items : [];
        savedCaptureItems = rows.map((r) => ({
          kind: "image",
          url: r.url,
          caption: `${r.filename} (${r.width}x${r.height})`,
          filename: r.filename,
        }));
        renderMedia(null);
      } catch (_e) {}
    }

    function stepMedia(delta) {
      openMediaPanel();
      if (!getVisibleMediaList().length) return;
      renderMedia(null, activeMediaIdx + delta);
    }

    function scrollVisibleBox(direction) {
      const target =
        chatOpen && dom.chatMessages.scrollHeight > dom.chatMessages.clientHeight
          ? dom.chatMessages
          : mediaOpen && dom.mediaGallery.scrollHeight > dom.mediaGallery.clientHeight
            ? dom.mediaGallery
            : chatOpen
              ? dom.chatMessages
              : mediaOpen
                ? dom.mediaGallery
                : null;
      if (!target) return;
      const step = Math.max(80, Math.round(target.clientHeight * 0.85));
      target.scrollBy({ top: direction * step, behavior: "smooth" });
    }

    function resetChatThread(announce) {
      dom.chatMessages.innerHTML = "";
      allMediaItems = [];
      activeMediaFilter = "all";
      activeMediaIdx = 0;
      dom.filterPills.forEach((p) => p.classList.toggle("active", p.dataset.filter === "all"));
      hasPriorAssistantReply = false;
      setAnchoredFrame(null, false);
      renderMedia([]);
      audio.stopSpeaking();
      showThinking(false);
      if (announce) addBubble("system", "Started a new chat.");
    }

    function restorePreviousThread(payload) {
      if (payload && payload.empty) {
        addBubble("system", "No previous chat in database.");
        return;
      }
      dom.chatMessages.innerHTML = "";
      const msgs = Array.isArray(payload && payload.messages) ? payload.messages : [];
      msgs.forEach((m) => addBubble(m.role === "user" ? "user" : "assistant", m.text || ""));
      hasPriorAssistantReply = msgs.some((m) => m.role === "assistant");
      setAnchoredFrame(payload && payload.image_b64 ? payload.image_b64 : null, false);
      openChatPanel();
      setStatus("listening", "Previous chat restored");
    }

    async function beginVoiceRecording(vadAutoCommit) {
      audio.stopSpeaking();
      const started = await audio.startMic({ vadAutoCommit: Boolean(vadAutoCommit) });
      if (!started) {
        addBubble("system", "Microphone unavailable or permission denied.");
        return false;
      }
      return true;
    }

    function commitRecordedVoice() {
      const frame = anchoredFrameB64 || camera.captureFrameBase64();
      wsClient.sendJson({
        type: "audio_commit",
        image_b64: frame || "",
        is_followup: hasPriorAssistantReply,
        transcribe_only: true,
        manual_trigger: true,
      });
    }

    function handleServerEvent(msg) {
      if (!msg || !msg.type) return;

      if (msg.type === "state_update") {
        const cfg = msg.payload && msg.payload.config;
        if (cfg) {
          camera.setMaxDimension(cfg.max_image_px);
          if (Number.isFinite(Number(cfg.voice_auto_send_sec))) {
            voiceAutoSendDurationSec = Number(cfg.voice_auto_send_sec);
          }
        }
        const st = String(msg.state || "SLEEPING");
        setStatus(st.toLowerCase(), msg.status_text || st);
        if (msg.remaining_sec && msg.remaining_sec > 0) {
          dom.listenTimerBadge.textContent = Math.ceil(msg.remaining_sec) + "s";
          dom.listenTimerBadge.classList.remove("hidden");
        } else {
          dom.listenTimerBadge.classList.add("hidden");
        }

        if (st === "THINKING") {
          if (pendingUserQueryText) {
            addBubble("user", pendingUserQueryText);
            pendingUserQueryText = null;
          }
          showThinking(true, msg.status_text || "Thinking...");
        } else {
          showThinking(false);
          if (st === "SLEEPING") pendingUserQueryText = null;
        }

        // Auto-listen after reply when entering FOLLOWUP
        if (st === "FOLLOWUP" && autoListenEnabled && lastReplyTriggeredByVoice && !audio.isRecording) {
          beginVoiceRecording(true);
        } else if (st === "SLEEPING" && audio.isRecording && audio.vadCommitEnabled) {
          audio.stopMic(false);
        }
        return;
      }

      if (msg.type === "transcript") {
        pendingUserQueryText = null;
        const text = msg.payload && msg.payload.text;
        if (text) addBubble("user", text);
        return;
      }

      if (msg.type === "hud_response") {
        showThinking(false);
        if (pendingUserQueryText) {
          addBubble("user", pendingUserQueryText);
          pendingUserQueryText = null;
        }
        const resp = (msg.payload && msg.payload.response) || msg.payload || {};
        const answer = resp.answer_text || "";
        if (answer) {
          addBubble("assistant", answer);
          hasPriorAssistantReply = true;
        }
        if (resp.ui_action === "show_captured") {
          openMediaPanel();
          if (anchoredFrameB64) dom.capturedPreviewBar.classList.remove("hidden");
          refreshSavedCaptures();
          if (Array.isArray(resp.media) && resp.media.length > 0) {
            activeMediaFilter = "all";
            dom.filterPills.forEach((pill) =>
              pill.classList.toggle("active", pill.dataset.filter === "all")
            );
            renderMedia(resp.media, 0);
          } else {
            renderMedia([], 0);
          }
        } else if (Array.isArray(resp.media) && resp.media.length > 0) {
          renderMedia(resp.media, 0);
          openMediaPanel();
        }
        if (resp.ui_action === "new_chat") resetChatThread(false);
        return;
      }

      if (msg.type === "tts_command") {
        const action = msg.payload && msg.payload.action;
        if (action === "stop") audio.stopSpeaking();
        else if (action === "speak" && msg.payload.text) audio.speak(msg.payload.text);
        return;
      }

      if (msg.type === "ui_action") {
        pendingUserQueryText = null;
        const p = msg.payload || {};
        const action = p.action;
        if (action === "transcript_preview") {
          startVoiceAutoSend(p.text || "", Boolean(p.is_followup));
        } else if (action === "new_chat") {
          resetChatThread(true);
        } else if (action === "restore_chat") {
          restorePreviousThread(p);
        } else if (action === "open_chat") {
          openChatPanel();
        } else if (action === "hide_chat") {
          hideChatPanel();
        } else if (action === "open_media") {
          openMediaPanel();
        } else if (action === "hide_media") {
          hideMediaPanel();
        } else if (action === "show_media") {
          if (p.filter && ["all", "image", "gif", "video", "captures"].includes(p.filter)) {
            activeMediaFilter = p.filter;
            dom.filterPills.forEach((pill) =>
              pill.classList.toggle("active", pill.dataset.filter === activeMediaFilter)
            );
            renderMedia(null);
          }
          openMediaPanel();
        } else if (action === "show_text") {
          hideMediaPanel();
          openChatPanel();
        } else if (action === "next_media") {
          stepMedia(1);
        } else if (action === "prev_media") {
          stepMedia(-1);
        } else if (action === "scroll_down") {
          scrollVisibleBox(1);
        } else if (action === "scroll_up") {
          scrollVisibleBox(-1);
        } else if (action === "new_scan") {
          captureAnchorOnly();
        } else if (action === "capture_saved") {
          setStatus("listening", "Saved " + (p.filename || "capture"));
          refreshSavedCaptures();
        }
        return;
      }

      if (msg.type === "error") {
        showThinking(false);
        const errText = (msg.payload && msg.payload.error) || msg.status_text || "Error occurred.";
        addBubble("system", errText);
      }
    }

    function sendQuery(text, forceFollowup) {
      const clean = (text || "").trim();
      if (!clean) return;
      if (!wsClient.isOpen()) {
        addBubble("system", "Waiting for server connection...");
        return;
      }

      const isFollowup = Boolean(forceFollowup || hasPriorAssistantReply);
      const frame = isFollowup ? null : (anchoredFrameB64 || camera.captureFrameBase64());
      pendingUserQueryText = clean;
      if (!isFollowup && frame && !anchoredFrameB64) {
        setAnchoredFrame(frame, false);
      }
      wsClient.sendJson({
        type: "text_query",
        query_text: clean,
        image_b64: frame || camera.captureFrameBase64() || "",
        is_followup: isFollowup,
      });
    }

    function captureAnchorOnly() {
      const frame = camera.captureFrameBase64();
      if (!frame) {
        addBubble("system", "Camera not ready — use Upload to pick an image.");
        return;
      }
      setAnchoredFrame(frame, true);
      wsClient.sendJson({ type: "capture_anchor", image_b64: frame });
      setStatus("listening", "View Captured");
    }

    function captureAndSaveOnly() {
      const frame = camera.captureFrameBase64() || anchoredFrameB64;
      if (!frame) {
        addBubble("system", "Camera not ready to save.");
        return;
      }
      wsClient.sendJson({
        type: "local_command",
        command: "capture_and_save",
        image_b64: frame,
      });
    }

    // Bind UI events
    dom.btnToggleMedia.addEventListener("click", () => { mediaOpen = !mediaOpen; syncToggles(); });
    dom.btnToggleChat.addEventListener("click", () => { chatOpen = !chatOpen; syncToggles(); });
    if (dom.btnToggleAutoListen) {
      dom.btnToggleAutoListen.addEventListener("click", () => {
        autoListenEnabled = !autoListenEnabled;
        syncToggles();
      });
    }
    dom.btnHideMedia.addEventListener("click", hideMediaPanel);
    dom.btnHideChat.addEventListener("click", hideChatPanel);
    dom.btnPrevMedia.addEventListener("click", () => stepMedia(-1));
    dom.btnNextMedia.addEventListener("click", () => stepMedia(1));
    dom.btnCapture.addEventListener("click", captureAnchorOnly);
    dom.btnRetake.addEventListener("click", captureAnchorOnly);
    dom.btnCaptureSave.addEventListener("click", captureAndSaveOnly);
    dom.btnClearAnchor.addEventListener("click", () => setAnchoredFrame(null, false));

    dom.btnNewChat.addEventListener("click", () => {
      wsClient.sendJson({ type: "new_chat" });
      resetChatThread(true);
    });
    dom.btnPrevChat.addEventListener("click", () => {
      wsClient.sendJson({ type: "local_command", command: "prev_chat" });
    });

    if (dom.uploadInput) {
      dom.uploadInput.addEventListener("change", (ev) => {
        const file = ev.target.files && ev.target.files[0];
        if (!file) return;
        const reader = new FileReader();
        reader.onload = () => {
          const dataUrl = String(reader.result || "");
          setAnchoredFrame(dataUrl, true);
          wsClient.sendJson({ type: "capture_anchor", image_b64: dataUrl });
          setStatus("listening", "Photo Loaded");
        };
        reader.readAsDataURL(file);
        dom.uploadInput.value = "";
      });
    }

    if (dom.vaultUploadInput) {
      dom.vaultUploadInput.addEventListener("change", async (ev) => {
        const file = ev.target.files && ev.target.files[0];
        if (!file) return;
        const fd = new FormData();
        fd.append("file", file);
        try {
          const res = await fetch("/api/rag/upload", { method: "POST", body: fd });
          if (res.ok) {
            const data = await res.json();
            addBubble("system", `Vault indexed ${data.uploaded} (${data.indexed_count} items).`);
          } else {
            addBubble("system", "Vault upload rejected.");
          }
        } catch (_e) {
          addBubble("system", "Vault upload failed.");
        }
        dom.vaultUploadInput.value = "";
      });
    }

    dom.queryInput.addEventListener("input", () => {
      if (voiceCountdownTimer) cancelVoiceAutoSend();
    });

    dom.queryForm.addEventListener("submit", (ev) => {
      ev.preventDefault();
      cancelVoiceAutoSend();
      const text = dom.queryInput.value.trim();
      if (!text) return;
      lastReplyTriggeredByVoice = false;
      dom.queryInput.value = "";
      sendQuery(text, hasPriorAssistantReply);
    });

    dom.btnMic.addEventListener("click", async () => {
      if (audio.isRecording) {
        audio.stopMic(false);
        commitRecordedVoice();
        return;
      }
      if (voiceCountdownTimer) {
        cancelVoiceAutoSend();
        dom.queryInput.value = "";
      }
      lastReplyTriggeredByVoice = true;
      await beginVoiceRecording(false);
    });

    dom.filterPills.forEach((pill) => {
      pill.addEventListener("click", () => {
        activeMediaFilter = pill.dataset.filter || "all";
        dom.filterPills.forEach((p) => p.classList.toggle("active", p === pill));
        if (activeMediaFilter === "captures") {
          refreshSavedCaptures();
        } else {
          renderMedia(null);
        }
      });
    });

    audio = new global.SpatialAudioAdapter({
      onPcmBytes: (bytes) => wsClient.sendBinary(bytes),
      onVadCommit: commitRecordedVoice,
      onTtsDone: () => wsClient.sendJson({ type: "tts_done" }),
      onMicState: (recording, isVad) => {
        dom.btnMic.classList.toggle("recording", recording);
        dom.micLabel.textContent = recording ? (isVad ? "Auto" : "Stop") : "Mic";
        if (recording) setStatus("listening", isVad ? "Listening (Follow-up)..." : "Listening...");
      },
    });

    wsClient = new global.SpatialWsClient({
      deviceId: deviceId,
      onOpen: () => setStatus("listening", "Ready"),
      onClose: () => setStatus("sleeping", "Reconnecting..."),
      onEvent: handleServerEvent,
    });

    syncToggles();
    camera.init();
    wsClient.connect();
    refreshSavedCaptures();
  }

  global.SpatialHudApp = { boot: boot };
})(window);
