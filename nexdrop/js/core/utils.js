/**
 * ============================================================================
 * NEXDROP CORE — UTILITIES, FORMATTERS & ACCESSIBILITY (21st.dev REFINED)
 * ============================================================================
 */

import { showToast } from './notifications.js';

export function formatDateTime(isoString) {
  if (!isoString) return '—';
  try {
    const d = new Date(isoString);
    if (isNaN(d.getTime())) return isoString;
    return d.toLocaleString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric',
      hour: 'numeric',
      minute: '2-digit',
      hour12: true
    });
  } catch (e) {
    return isoString;
  }
}

export function formatDate(isoDateString) {
  if (!isoDateString) return '—';
  try {
    const d = new Date(isoDateString);
    if (isNaN(d.getTime())) return isoDateString;
    return d.toLocaleDateString('en-US', {
      month: 'short',
      day: 'numeric',
      year: 'numeric'
    });
  } catch (e) {
    return isoDateString;
  }
}

/**
 * Returns HTML markup for a standardized status pill with pulse dot
 */
export function renderStatusBadge(status) {
  if (!status) return `<span class="status-badge">Unknown</span>`;
  const normalized = status.toUpperCase();
  const readable = normalized.replace(/_/g, ' ');

  let cssClass = 'status-expected';
  if (['RECEIVED', 'RECEIVED_AT_RECEPTION'].includes(normalized)) {
    cssClass = 'status-received';
  } else if (['BOOKED', 'SCHEDULED'].includes(normalized)) {
    cssClass = 'status-booked';
  } else if (['ASSIGNED', 'OUT_FOR_DELIVERY', 'IN_TRANSIT'].includes(normalized)) {
    cssClass = 'status-assigned';
  } else if (['DELIVERED', 'COMPLETED'].includes(normalized)) {
    cssClass = 'status-delivered';
  } else if (['FAILED', 'DELIVERY_FAILED', 'CANCELLED', 'RETURNED'].includes(normalized)) {
    cssClass = 'status-failed';
  }

  return `<span class="status-badge ${cssClass}">${readable}</span>`;
}

/**
 * Returns HTML markup for a courier chip with badge
 */
export function renderCourierBadge(courier) {
  if (!courier) return '<span class="text-muted">Standard Delivery</span>';
  return `<span class="font-medium" style="color: var(--nd-slate-900);">${escapeHtml(courier)}</span>`;
}

/**
 * Returns HTML markup for a shopping platform badge with clean brand styling
 * Supports Amazon, Flipkart, Myntra, Meesho, Ajio, BlueDart, Delhivery, DTDC, and Other
 */
export function renderPlatformBadge(platform) {
  const p = (platform || '').toLowerCase();
  if (p.includes('amazon')) {
    return `<span class="platform-badge platform-amazon"><span class="platform-badge-icon">📦</span> Amazon</span>`;
  } else if (p.includes('flipkart')) {
    return `<span class="platform-badge platform-flipkart"><span class="platform-badge-icon">⚡</span> Flipkart</span>`;
  } else if (p.includes('myntra')) {
    return `<span class="platform-badge platform-myntra"><span class="platform-badge-icon">🛍️</span> Myntra</span>`;
  } else if (p.includes('meesho')) {
    return `<span class="platform-badge platform-meesho"><span class="platform-badge-icon">🛍️</span> Meesho</span>`;
  } else if (p.includes('ajio')) {
    return `<span class="platform-badge platform-ajio"><span class="platform-badge-icon">👔</span> Ajio</span>`;
  } else if (p.includes('bluedart')) {
    return `<span class="platform-badge platform-bluedart"><span class="platform-badge-icon">🚀</span> Blue Dart</span>`;
  } else if (p.includes('delhivery')) {
    return `<span class="platform-badge platform-delhivery"><span class="platform-badge-icon">🚚</span> Delhivery</span>`;
  } else if (p.includes('dtdc')) {
    return `<span class="platform-badge platform-dtdc"><span class="platform-badge-icon">📦</span> DTDC</span>`;
  }
  return `<span class="platform-badge platform-other"><span class="platform-badge-icon">🚚</span> ${escapeHtml(platform || 'Shopping Store')}</span>`;
}

/**
 * Escape HTML to prevent XSS
 */
export function escapeHtml(str) {
  if (!str) return '';
  return String(str)
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&#039;');
}

/**
 * Modal helpers with keyboard accessibility and backdrop dismissal
 */
export function openModal(modalId) {
  const el = document.getElementById(modalId);
  if (el) {
    el.classList.add('active');
    // Trap focus inside modal
    const focusable = el.querySelector('input, select, textarea, button');
    if (focusable) focusable.focus();
  }
}

export function closeModal(modalId) {
  if (modalId) {
    const el = document.getElementById(modalId);
    if (el) el.classList.remove('active');
  } else {
    document.querySelectorAll('.modal-overlay.active, .modal.active').forEach(m => m.classList.remove('active'));
  }
}

// Global modal accessibility setup
if (typeof window !== 'undefined') {
  // ESC key closes any open modal
  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape') {
      closeModal();
    }
  });

  // Clicking backdrop outside modal dialog closes modal
  document.addEventListener('click', (e) => {
    if (e.target && (e.target.classList.contains('modal-overlay') || e.target.classList.contains('modal'))) {
      closeModal();
    }
  });
}
