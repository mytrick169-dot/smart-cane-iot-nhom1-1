'use strict';

const DEVICE_ID = 'cane-01';
const OBSTACLE_LIMIT_CM = 50;

const state = {
  online: false,
  distanceCm: null,
  sosActive: false,
  soundEnabled: true,
  isLive: false,
  events: []
};

let audioCtx = null;
let lastBeepAt = 0;

function resolveBackendUrl() {
  const { protocol, origin, port } = window.location;
  if ((protocol === 'http:' || protocol === 'https:') && port !== '5500' && origin && origin !== 'null') {
    return origin;
  }
  try {
    const saved = localStorage.getItem('smartcane_backend_url');
    if (saved && saved.trim()) return saved.trim();
  } catch (_) {}
  return 'http://localhost:8081';
}

function playBeep(freq = 880, durationMs = 140) {
  if (!state.soundEnabled) return;
  const now = Date.now();
  if (now - lastBeepAt < 1200) return;
  lastBeepAt = now;
  try {
    const AudioContextClass = window.AudioContext || window.webkitAudioContext;
    if (!AudioContextClass) return;
    if (!audioCtx) audioCtx = new AudioContextClass();
    if (audioCtx.state === 'suspended') audioCtx.resume();
    const osc = audioCtx.createOscillator();
    const gain = audioCtx.createGain();
    osc.frequency.value = freq;
    gain.gain.value = 0.08;
    osc.connect(gain);
    gain.connect(audioCtx.destination);
    osc.start();
    osc.stop(audioCtx.currentTime + durationMs / 1000);
  } catch (_) {}
}

function addEvent(title, detail, level = 'info', timeStr = null) {
  state.events.unshift({
    title,
    detail,
    level,
    time: timeStr || new Date().toLocaleTimeString('vi-VN')
  });
  if (state.events.length > 40) state.events.pop();
  renderEvents();
}

function renderEvents() {
  const container = document.getElementById('event-list');
  if (!container) return;
  if (state.events.length === 0) {
    container.innerHTML = '<div class="muted">Chưa có sự kiện nào.</div>';
    return;
  }
  container.innerHTML = '';
  state.events.forEach((ev) => {
    const item = document.createElement('div');
    item.className = `event-item ${ev.level === 'danger' ? 'danger' : ''}`;

    const main = document.createElement('div');
    main.className = 'event-main';
    const strong = document.createElement('strong');
    strong.textContent = ev.title;
    const span = document.createElement('span');
    span.textContent = ev.detail;
    main.append(strong, span);

    const time = document.createElement('span');
    time.className = 'event-time';
    time.textContent = ev.time;

    item.append(main, time);
    container.appendChild(item);
  });
}

function setFeedback(text, color = '#94a3b8') {
  const el = document.getElementById('cmd-feedback');
  if (!el) return;
  el.textContent = text;
  el.style.color = color;
}

function updateUI() {
  // Online status
  const devDot = document.getElementById('device-dot');
  const devText = document.getElementById('device-status-text');
  if (devDot) devDot.className = `dot ${state.online ? 'online' : ''}`;
  if (devText) devText.textContent = state.online ? 'TRỰC TUYẾN' : 'NGOẠI TUYẾN';

  // Card 1: Distance
  const valDist = document.getElementById('val-distance');
  const barDist = document.getElementById('bar-distance');
  const badgeDist = document.getElementById('badge-distance');
  const noteDist = document.getElementById('note-distance');
  const cardDist = document.getElementById('card-distance');

  const hasDist = typeof state.distanceCm === 'number' && Number.isFinite(state.distanceCm);
  const danger = hasDist && state.distanceCm < OBSTACLE_LIMIT_CM;

  if (valDist) valDist.textContent = hasDist ? state.distanceCm.toFixed(1) : '--';
  if (barDist) {
    const pct = hasDist ? Math.max(5, Math.min(100, (state.distanceCm / 200) * 100)) : 0;
    barDist.style.width = `${pct}%`;
    barDist.className = `progress-fill ${danger ? 'danger' : 'safe'}`;
  }
  if (badgeDist) {
    badgeDist.textContent = !hasDist ? 'CHƯA CÓ DỮ LIỆU' : (danger ? '⚠️ VẬT CẢN GẦN' : '✓ AN TOÀN');
    badgeDist.className = `state-badge ${danger ? 'danger' : 'safe'}`;
  }
  if (noteDist) {
    noteDist.textContent = danger
      ? 'Còi đang bíp nhịp 0.1s / 0.1s'
      : 'Ngưỡng cảnh báo < 50 cm';
  }
  if (cardDist) cardDist.classList.toggle('danger-glow', danger);

  // Card 2: SOS
  const valSos = document.getElementById('val-sos');
  const badgeSos = document.getElementById('badge-sos');
  const noteSos = document.getElementById('note-sos');
  const cardSos = document.getElementById('card-sos');
  const sosBanner = document.getElementById('sos-banner');

  if (valSos) {
    valSos.textContent = state.sosActive ? 'KHẨN CẤP SOS' : 'AN TOÀN';
    valSos.className = `metric-value ${state.sosActive ? 'sos-alert' : 'sos-ok'}`;
  }
  if (badgeSos) {
    badgeSos.textContent = state.sosActive ? '🔊 CÒI: HÚ LIÊN TỤC' : 'CÒI: TẮT';
    badgeSos.className = `state-badge ${state.sosActive ? 'danger' : 'safe'}`;
  }
  if (noteSos) {
    noteSos.textContent = state.sosActive
      ? 'Bấm "Tắt báo động SOS" hoặc nhấn ngắn nút trên gậy'
      : 'Giữ nút 3s bật • Nhấn ngắn tắt';
  }
  if (cardSos) cardSos.classList.toggle('danger-glow', state.sosActive);
  if (sosBanner) sosBanner.classList.toggle('active', state.sosActive);

  if (state.sosActive) {
    playBeep(1040, 220);
  } else if (danger) {
    playBeep(720, 100);
  }
}

const backend = {
  url: resolveBackendUrl(),
  eventSource: null,
  pollTimer: null,
  reconnectTimer: null,
  sseConnected: false,

  setBadge(label, dotClass, modalMsg) {
    const dot = document.getElementById('backend-dot');
    const txt = document.getElementById('backend-label');
    const msg = document.getElementById('modal-status');
    if (dot) dot.className = `dot ${dotClass}`;
    if (txt) txt.textContent = label;
    if (msg && modalMsg) msg.textContent = modalMsg;
  },

  async fetchJson(path) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), 5000);
    try {
      const res = await fetch(`${this.url}${path}`, { signal: controller.signal, cache: 'no-store' });
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return await res.json();
    } finally {
      clearTimeout(timer);
    }
  },

  async sendCommand(cmd) {
    const res = await fetch(`${this.url}/api/devices/${DEVICE_ID}/commands`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ cmd }),
      cache: 'no-store'
    });
    if (!res.ok) throw new Error(`HTTP ${res.status}`);
    return res.json();
  },

  applyTelemetry(data, markOnline = true) {
    if (!data || typeof data !== 'object') return;
    const rawDist = data.distanceCm !== undefined ? data.distanceCm : data.distance_cm;
    state.distanceCm = rawDist !== null && rawDist !== undefined ? Number(rawDist) : null;

    const rawSos = data.sosActive !== undefined ? data.sosActive : data.sos_active;
    if (rawSos !== null && rawSos !== undefined) {
      state.sosActive = Boolean(rawSos);
    }
    if (markOnline) state.online = true;
    updateUI();
  },

  applyIncident(inc) {
    if (!inc || typeof inc !== 'object') return;
    const timeStr = inc.receivedAt ? new Date(inc.receivedAt).toLocaleTimeString('vi-VN') : null;
    if (inc.type === 'SOS') {
      state.sosActive = true;
      addEvent('🚨 BÁO ĐỘNG SOS KHẨN CẤP', `Mã sự kiện: ${inc.eventId || '--'}`, 'danger', timeStr);
    } else if (inc.type === 'CANCEL') {
      state.sosActive = false;
      addEvent('✓ Đã tắt báo động SOS', `Mã sự kiện: ${inc.eventId || '--'}`, 'info', timeStr);
    }
    updateUI();
  },

  scheduleReconnect() {
    if (this.reconnectTimer) return;
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      this.connect(this.url);
    }, 4000);
  },

  disconnect(toDemo = false) {
    if (this.reconnectTimer) { clearTimeout(this.reconnectTimer); this.reconnectTimer = null; }
    if (this.pollTimer) { clearInterval(this.pollTimer); this.pollTimer = null; }
    if (this.eventSource) {
      try { this.eventSource.close(); } catch (_) {}
      this.eventSource = null;
    }
    this.sseConnected = false;
    state.isLive = false;
    if (toDemo) {
      this.setBadge('Demo (Offline)', 'warn', 'Đang chạy chế độ Demo offline.');
    }
  },

  async connect(rawUrl) {
    this.disconnect(false);
    let normalized = (rawUrl || this.url).trim().replace(/\/+$/, '');
    this.url = normalized;
    this.setBadge('Đang kết nối...', 'warn', `Đang kết nối tới ${this.url}...`);

    try {
      const status = await this.fetchJson(`/api/devices/${DEVICE_ID}/status`);
      state.online = Boolean(status.online);

      try {
        const latest = await this.fetchJson(`/api/devices/${DEVICE_ID}/telemetry/latest`);
        this.applyTelemetry(latest, false);
      } catch (_) {}

      try {
        const list = await this.fetchJson(`/api/devices/${DEVICE_ID}/incidents?limit=15`);
        if (Array.isArray(list) && list.length > 0) {
          if (state.online) {
            state.sosActive = list[0].type === 'SOS';
          }
          list.slice().reverse().forEach((inc) => {
            const t = inc.receivedAt ? new Date(inc.receivedAt).toLocaleTimeString('vi-VN') : null;
            if (inc.type === 'SOS') {
              addEvent('🚨 BÁO ĐỘNG SOS', `Mã: ${inc.eventId}`, 'danger', t);
            } else if (inc.type === 'CANCEL') {
              addEvent('✓ Hủy báo động SOS', `Mã: ${inc.eventId}`, 'info', t);
            }
          });
        }
      } catch (_) {}

      state.isLive = true;
      this.setBadge('LIVE', 'online', `Đã kết nối Backend LIVE: ${this.url}`);
      addEvent('📡 Kết nối Backend thành công', this.url, 'info');
      this.openSse();
      updateUI();
    } catch (_) {
      state.isLive = false;
      state.online = false;
      this.setBadge('Mất kết nối', '', `Không nối được ${this.url} — sẽ tự thử lại.`);
      updateUI();
      this.scheduleReconnect();
    }
  },

  openSse() {
    if (typeof EventSource === 'undefined') {
      this.startPolling();
      return;
    }
    const es = new EventSource(`${this.url}/api/devices/${DEVICE_ID}/stream`);
    this.eventSource = es;

    es.addEventListener('connected', () => {
      this.sseConnected = true;
      if (this.pollTimer) { clearInterval(this.pollTimer); this.pollTimer = null; }
    });

    es.addEventListener('status', (e) => {
      try {
        const data = JSON.parse(e.data);
        state.online = Boolean(data.online);
        updateUI();
      } catch (_) {}
    });

    es.addEventListener('telemetry', (e) => {
      try { this.applyTelemetry(JSON.parse(e.data), true); } catch (_) {}
    });

    es.addEventListener('incident', (e) => {
      try { this.applyIncident(JSON.parse(e.data)); } catch (_) {}
    });

    es.onerror = () => {
      this.sseConnected = false;
      this.startPolling();
      this.setBadge('Tái kết nối...', 'warn', 'Mất SSE stream, đang tự kết nối lại...');
      this.scheduleReconnect();
    };
  },

  startPolling() {
    if (this.pollTimer) return;
    this.pollTimer = setInterval(async () => {
      if (!state.isLive || this.sseConnected) return;
      try {
        const st = await this.fetchJson(`/api/devices/${DEVICE_ID}/status`);
        state.online = Boolean(st.online);
        const latest = await this.fetchJson(`/api/devices/${DEVICE_ID}/telemetry/latest`);
        this.applyTelemetry(latest, false);
      } catch (_) {}
    }, 5000);
  }
};

async function triggerFindCane(btn) {
  if (!state.isLive) {
    setFeedback('Chế độ Demo: hãy kết nối Backend LIVE để gọi gậy thật.', '#f59e0b');
    addEvent('🔔 Tìm gậy (Demo)', 'Cần kết nối Backend LIVE để gửi lệnh MQTT', 'info');
    return;
  }
  btn.disabled = true;
  try {
    await backend.sendCommand('FIND_CANE');
    setFeedback('🔔 Đã gửi lệnh FIND_CANE — còi trên gậy sẽ bíp 5 giây!', '#38bdf8');
    addEvent('🔔 Đã gửi lệnh Tìm gậy', 'Topic: smartcane/cane-01/commands', 'info');
  } catch (err) {
    setFeedback(`Lỗi gửi lệnh FIND_CANE (${err.message}). Kiểm tra Backend/MQTT!`, '#ef4444');
  } finally {
    setTimeout(() => { btn.disabled = false; }, 1500);
  }
}

async function triggerCancelSos(btn) {
  if (btn) btn.disabled = true;
  if (!state.isLive) {
    state.sosActive = false;
    setFeedback('✓ Đã tắt báo động SOS (Chế độ Demo).', '#10b981');
    addEvent('✓ Tắt báo động SOS (Demo)', 'Đã tắt cảnh báo trên giao diện', 'info');
    updateUI();
    if (btn) btn.disabled = false;
    return;
  }
  try {
    await backend.sendCommand('CANCEL_SOS');
    state.sosActive = false;
    setFeedback('✓ Đã gửi lệnh CANCEL_SOS xuống gậy thành công!', '#10b981');
    addEvent('🛑 Đã gửi lệnh Tắt báo động SOS', 'Lệnh CANCEL_SOS đã gửi xuống ESP32', 'info');
    updateUI();
  } catch (err) {
    setFeedback(`Lỗi gửi lệnh CANCEL_SOS (${err.message}). Kiểm tra Backend/MQTT!`, '#ef4444');
  } finally {
    if (btn) setTimeout(() => { btn.disabled = false; }, 1000);
  }
}

window.addEventListener('DOMContentLoaded', () => {
  const inputUrl = document.getElementById('input-backend-url');
  if (inputUrl) inputUrl.value = backend.url;

  const modal = document.getElementById('backend-modal');
  document.getElementById('btn-backend')?.addEventListener('click', () => modal?.classList.add('open'));
  document.getElementById('btn-close-modal')?.addEventListener('click', () => modal?.classList.remove('open'));
  modal?.addEventListener('click', (e) => { if (e.target === modal) modal.classList.remove('open'); });

  document.getElementById('btn-save-connect')?.addEventListener('click', () => {
    const val = (inputUrl?.value || '').trim() || resolveBackendUrl();
    try { localStorage.setItem('smartcane_backend_url', val); } catch (_) {}
    backend.connect(val);
    modal?.classList.remove('open');
  });

  document.getElementById('btn-use-mock')?.addEventListener('click', () => {
    backend.disconnect(true);
    state.online = true;
    state.distanceCm = 120;
    state.sosActive = false;
    updateUI();
    modal?.classList.remove('open');
  });

  document.querySelectorAll('[data-demo]').forEach((btn) => {
    btn.addEventListener('click', () => {
      backend.disconnect(true);
      state.online = true;
      const mode = btn.dataset.demo;
      if (mode === 'normal') {
        state.distanceCm = 135;
        state.sosActive = false;
        addEvent('🟢 Demo: Bình thường', 'Khoảng cách 135 cm, không có SOS', 'info');
      } else if (mode === 'obstacle') {
        state.distanceCm = 28;
        state.sosActive = false;
        addEvent('🟡 Demo: Vật cản gần', 'Khoảng cách 28 cm (< 50 cm)', 'info');
      } else if (mode === 'sos') {
        state.distanceCm = 90;
        state.sosActive = true;
        addEvent('🚨 Demo: Báo động SOS', 'Mô phỏng giữ nút SOS 3 giây', 'danger');
      }
      updateUI();
      modal?.classList.remove('open');
    });
  });

  document.getElementById('btn-sound')?.addEventListener('click', (e) => {
    state.soundEnabled = !state.soundEnabled;
    e.currentTarget.textContent = state.soundEnabled ? '🔊 Âm báo: BẬT' : '🔇 Âm báo: TẮT';
    e.currentTarget.classList.toggle('active', state.soundEnabled);
  });

  const btnFind = document.getElementById('btn-find-cane');
  const btnCancel = document.getElementById('btn-cancel-sos');
  const btnBannerCancel = document.getElementById('btn-banner-cancel');
  btnFind?.addEventListener('click', () => triggerFindCane(btnFind));
  btnCancel?.addEventListener('click', () => triggerCancelSos(btnCancel));
  btnBannerCancel?.addEventListener('click', () => triggerCancelSos(btnBannerCancel));

  document.getElementById('btn-clear-events')?.addEventListener('click', () => {
    state.events = [];
    renderEvents();
  });

  // Đồng hồ trên header
  const updateClock = () => {
    const el = document.getElementById('clock-text');
    if (el) el.textContent = new Date().toLocaleTimeString('vi-VN');
  };
  updateClock();
  setInterval(updateClock, 1000);

  renderEvents();
  updateUI();
  backend.connect(backend.url);

  // Đăng ký Service Worker an toàn cho PWA (không lỗi trên HTTP LAN)
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('./sw.js').catch(() => {});
  }
});
