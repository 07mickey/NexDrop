/**
 * ============================================================================
 * NEXDROP CORE — REAL-TIME SSE (SERVER-SENT EVENTS) CLIENT
 * Manages secure ticket-based EventSource connections, reconnection with
 * exponential backoff, Last-Event-ID recovery, and DOM event broadcasting.
 * ============================================================================
 */

import { API_CONFIG, NexDropAPI } from './api.js';
import { showToast } from './notifications.js';

class SseManager {
  constructor() {
    this.eventSource = null;
    this.lastEventId = null;
    this.reconnectAttempts = 0;
    this.maxReconnectAttempts = 10;
    this.baseDelayMs = 1000;
    this.reconnectTimer = null;
    this.isConnected = false;
    this.isConnecting = false;
    this.showToasts = true;
  }

  /**
   * Initializes and establishes an SSE stream connection.
   */
  async connect(options = {}) {
    if (this.eventSource && this.isConnected) {
      console.debug('[SSE] Stream already connected.');
      return;
    }

    if (this.isConnecting) {
      console.debug('[SSE] Connection already in progress.');
      return;
    }

    this.isConnecting = true;
    if (options.showToasts !== undefined) {
      this.showToasts = options.showToasts;
    }

    try {
      // 1. Obtain short-lived single-use ticket
      const ticketRes = await NexDropAPI.notifications.getStreamTicket();
      if (!ticketRes || !ticketRes.ticket) {
        throw new Error('Failed to obtain SSE ticket from backend');
      }

      const ticket = ticketRes.ticket;
      let streamUrl = `${API_CONFIG.BASE_URL}/notifications/stream?ticket=${encodeURIComponent(ticket)}`;
      if (this.lastEventId) {
        streamUrl += `&lastEventId=${encodeURIComponent(this.lastEventId)}`;
      }

      console.info('[SSE] Opening EventSource stream with ticket...');
      this.eventSource = new EventSource(streamUrl);

      // Initial Handshake
      this.eventSource.addEventListener('connected', (event) => {
        this.isConnected = true;
        this.isConnecting = false;
        this.reconnectAttempts = 0;
        try {
          const payload = JSON.parse(event.data);
          console.info('[SSE] Handshake acknowledged:', payload);
          window.dispatchEvent(new CustomEvent('nexdrop:sse_connected', { detail: payload }));
        } catch (e) {
          console.debug('[SSE] Connected event received');
        }
      });

      // Notification Events
      this.eventSource.addEventListener('notification', (event) => {
        if (event.lastEventId) {
          this.lastEventId = event.lastEventId;
        }

        try {
          const data = JSON.parse(event.data);
          if (data.eventId) {
            this.lastEventId = data.eventId;
          }
          console.info('[SSE] Notification received:', data);

          // Dispatch standard DOM event for page listeners
          window.dispatchEvent(new CustomEvent('nexdrop:notification', { detail: data }));

          // Show Toast notification if enabled
          if (this.showToasts && data.title && data.message) {
            const toastType = data.notificationType?.includes('CANCEL') || data.notificationType?.includes('REJECT')
              ? 'error'
              : (data.notificationType?.includes('PROGRESS') ? 'info' : 'success');
            showToast(`${data.title}: ${data.message}`, toastType);
          }
        } catch (err) {
          console.error('[SSE] Failed to parse notification payload:', err);
        }
      });

      // Generic message handler
      this.eventSource.onmessage = (event) => {
        if (event.lastEventId) {
          this.lastEventId = event.lastEventId;
        }
        try {
          const data = JSON.parse(event.data);
          window.dispatchEvent(new CustomEvent('nexdrop:message', { detail: data }));
        } catch (e) {
          // heartbeat or non-JSON message
        }
      };

      // Error handler
      this.eventSource.onerror = (err) => {
        console.warn('[SSE] EventSource connection error or disconnect:', err);
        this.isConnected = false;
        this.isConnecting = false;
        this.close();
        this.scheduleReconnect();
      };

    } catch (error) {
      console.warn('[SSE] Unable to establish SSE connection:', error.message);
      this.isConnected = false;
      this.isConnecting = false;
      this.scheduleReconnect();
    }
  }

  /**
   * Exponential backoff reconnection scheduler.
   */
  scheduleReconnect() {
    if (this.reconnectAttempts >= this.maxReconnectAttempts) {
      console.warn('[SSE] Max reconnection attempts reached. Halting automatic retries.');
      window.dispatchEvent(new CustomEvent('nexdrop:sse_disconnected', { detail: { maxAttemptsReached: true } }));
      return;
    }

    const delay = Math.min(this.baseDelayMs * Math.pow(1.5, this.reconnectAttempts), 15000);
    this.reconnectAttempts++;
    console.info(`[SSE] Reconnecting in ${Math.round(delay)}ms (attempt ${this.reconnectAttempts}/${this.maxReconnectAttempts})...`);

    clearTimeout(this.reconnectTimer);
    this.reconnectTimer = setTimeout(() => {
      this.connect();
    }, delay);
  }

  /**
   * Closes active connection.
   */
  close() {
    clearTimeout(this.reconnectTimer);
    if (this.eventSource) {
      try {
        this.eventSource.close();
      } catch (ignored) {}
      this.eventSource = null;
    }
    this.isConnected = false;
    this.isConnecting = false;
  }
}

export const sseManager = new SseManager();

// Automatically close SSE on page unload
if (typeof window !== 'undefined') {
  window.addEventListener('beforeunload', () => {
    sseManager.close();
  });
}

export function initSseStream(options = {}) {
  sseManager.connect(options);
  return sseManager;
}

export function disconnectSse() {
  sseManager.close();
}
