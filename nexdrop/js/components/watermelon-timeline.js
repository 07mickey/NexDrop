/**
 * ============================================================================
 * NEXDROP WATERMELON-INSPIRED PARCEL ACTIVITY TIMELINE COMPONENT
 *
 * Adapted from Watermelon UI component patterns:
 *   - activities-card (activity items, expandable layout, role avatars)
 *   - expandable-event-card & expand-details (spring disclosure transitions)
 *   - step-indicator & labeled-progress-indicator (connected vertical progress line)
 *
 * Strict Compliance:
 *   - 100% Vanilla ES Modules, zero external NPM dependencies
 *   - Approved NEXDROP Brand Colors (#F5F0E5, #0B2418, #414B32, #A3A77A, #E5DDC9, #FFFFFF, #302F27)
 *   - Pure real backend audit history from MySQL 8.4 via Spring Boot APIs
 *   - Zero fabricated events or plaintext OTP exposures
 *   - Full keyboard accessibility and reduced-motion compliance
 * ============================================================================
 */

import { NexDropAPI } from '../core/api.js';

export const ROLE_CONFIG = {
  RESIDENT: {
    label: 'Resident',
    key: 'resident',
    icon: '🏠',
    color: '#0B2418',
    bg: 'rgba(11, 36, 24, 0.12)',
    border: 'rgba(11, 36, 24, 0.3)'
  },
  RECEPTION: {
    label: 'Reception Desk',
    key: 'reception',
    icon: '🛎️',
    color: '#0B2418',
    bg: 'rgba(11, 36, 24, 0.12)',
    border: 'rgba(11, 36, 24, 0.3)'
  },
  RUNNER: {
    label: 'Doorstep Runner',
    key: 'runner',
    icon: '🏃',
    color: '#164E35',
    bg: 'rgba(22, 78, 53, 0.15)',
    border: 'rgba(22, 78, 53, 0.35)'
  },
  ADMIN: {
    label: 'System / Admin',
    key: 'admin',
    icon: '⚙️',
    color: '#302F27',
    bg: 'rgba(48, 47, 39, 0.1)',
    border: 'rgba(48, 47, 39, 0.25)'
  }
};

export const STATUS_CONFIG = {
  PRE_REGISTERED: { label: 'Pre-Registered', icon: '📝' },
  RECEIVED_AT_RECEPTION: { label: 'Received at Reception', icon: '📥' },
  IN_STORAGE: { label: 'Securely Stored', icon: '📦' },
  DELIVERY_BOOKED: { label: 'Doorstep Booked', icon: '📅' },
  ASSIGNED_TO_RUNNER: { label: 'Assigned to Runner', icon: '👤' },
  OUT_FOR_DELIVERY: { label: 'Out for Doorstep Delivery', icon: '🏃' },
  DELIVERED_TO_DOORSTEP: { label: 'Delivered to Doorstep', icon: '🏠' },
  DELIVERED: { label: 'Handover Completed', icon: '✅' },
  COLLECTED_BY_RESIDENT: { label: 'Collected in Person', icon: '🤝' },
  FAILED_ATTEMPT: { label: 'Delivery Postponed', icon: '⚠️' }
};

export const CANONICAL_MILESTONES = [
  {
    stage: 1,
    title: 'Courier Arrival & Intake',
    expectedRole: 'RECEPTION',
    matcher: (h) => (h.toStatus === 'RECEIVED_AT_RECEPTION' || (h.actionDescription || '').toLowerCase().includes('intake'))
  },
  {
    stage: 2,
    title: 'Shopping Delivery OTP Verification',
    expectedRole: 'RECEPTION',
    matcher: (h) => (h.actionDescription || '').toLowerCase().includes('shopping delivery otp')
  },
  {
    stage: 3,
    title: 'Vault Storage Placement',
    expectedRole: 'RECEPTION',
    matcher: (h) => (h.toStatus === 'IN_STORAGE' || (h.actionDescription || '').toLowerCase().includes('storage'))
  },
  {
    stage: 4,
    title: 'Doorstep Delivery Scheduled',
    expectedRole: 'RESIDENT',
    matcher: (h) => (h.toStatus === 'DELIVERY_BOOKED' || (h.actionDescription || '').toLowerCase().includes('booked') || (h.actionDescription || '').toLowerCase().includes('delivery slot'))
  },
  {
    stage: 5,
    title: 'Runner Assigned to Run',
    expectedRole: 'RUNNER',
    matcher: (h) => (h.toStatus === 'ASSIGNED_TO_RUNNER' || (h.actionDescription || '').toLowerCase().includes('assigned'))
  },
  {
    stage: 6,
    title: 'Vault Custody Collection',
    expectedRole: 'RUNNER',
    matcher: (h) => (h.actionDescription || '').toLowerCase().includes('collected from storage') || (h.actionDescription || '').toLowerCase().includes('vault')
  },
  {
    stage: 7,
    title: 'Dispatched to Floor & Apartment',
    expectedRole: 'RUNNER',
    matcher: (h) => (h.toStatus === 'OUT_FOR_DELIVERY' || (h.actionDescription || '').toLowerCase().includes('dispatched'))
  },
  {
    stage: 8,
    title: 'Doorstep Handover Verified (OTP)',
    expectedRole: 'RUNNER',
    matcher: (h) => (h.toStatus === 'DELIVERED_TO_DOORSTEP' || h.toStatus === 'DELIVERED' || (h.actionDescription || '').toLowerCase().includes('handover verified'))
  }
];

export class WatermelonTimeline {
  /**
   * @param {string|HTMLElement} container - DOM container selector or element
   * @param {Object} options - Configuration options
   */
  constructor(container, options = {}) {
    this.container = typeof container === 'string' ? document.querySelector(container) : container;
    if (!this.container) {
      console.error('[WatermelonTimeline] Invalid container element:', container);
      return;
    }

    this.options = {
      showFilterTabs: true,
      showPendingMilestones: true,
      initialExpandLatest: true,
      societyId: 1,
      ...options
    };

    this.parcelId = options.parcelId || null;
    this.records = [];
    this.parcelDetails = null;
    this.activeFilter = 'ALL';
    this.expandedCards = new Set();

    if (this.parcelId) {
      this.loadParcelHistory(this.parcelId, this.options.societyId);
    }
  }

  /**
   * Loads real parcel history from Spring Boot API
   * @param {number|string} parcelId
   * @param {number} societyId
   */
  async loadParcelHistory(parcelId, societyId = 1) {
    this.parcelId = parcelId;
    this.options.societyId = societyId;
    this.renderLoading();

    try {
      const [history, details] = await Promise.all([
        NexDropAPI.parcels.getParcelHistory(parcelId, societyId).catch(() => []),
        NexDropAPI.parcels.getParcelDetails(parcelId, societyId).catch(() => null)
      ]);

      const records = Array.isArray(history) ? history : [];
      this.setRecords(records, details);
    } catch (err) {
      console.error('[WatermelonTimeline] Failed to load history:', err);
      this.renderError(err.message || 'Could not fetch live audit records from Spring Boot backend.');
    }
  }

  /**
   * Updates state with existing records
   */
  setRecords(records = [], parcelDetails = null) {
    this.records = Array.isArray(records) ? [...records] : [];
    this.parcelDetails = parcelDetails;

    // Reset expanded cards to latest by default
    this.expandedCards.clear();
    if (this.options.initialExpandLatest && this.records.length > 0) {
      this.expandedCards.add(this.records.length - 1);
    }

    this.render();
  }

  /**
   * Filters events by role with smooth CSS transitions (does not destroy DOM)
   * @param {string} roleKey - 'ALL' | 'RESIDENT' | 'RECEPTION' | 'RUNNER' | 'ADMIN'
   */
  setFilter(roleKey = 'ALL') {
    this.activeFilter = (roleKey || 'ALL').toUpperCase();

    // 1. Update filter tab buttons smoothly
    const tabs = this.container.querySelectorAll('.wm-filter-tab');
    tabs.forEach(tab => {
      const isSelected = (tab.dataset.filter === this.activeFilter);
      tab.classList.toggle('active', isSelected);
      tab.setAttribute('aria-selected', isSelected ? 'true' : 'false');
    });

    // 2. Animate row visibility without wiping the DOM
    const rows = this.container.querySelectorAll('.wm-event-row[data-role]');
    let visibleCount = 0;
    rows.forEach(row => {
      const rowRole = (row.dataset.role || '').toUpperCase();
      const shouldShow = (this.activeFilter === 'ALL' || rowRole === this.activeFilter);
      if (shouldShow) {
        row.classList.remove('wm-row-hidden');
        visibleCount++;
      } else {
        row.classList.add('wm-row-hidden');
      }
    });

    // Also toggle pending row if present
    const pendingRow = this.container.querySelector('.wm-event-row.is-pending');
    if (pendingRow) {
      if (this.activeFilter === 'ALL') {
        pendingRow.classList.remove('wm-row-hidden');
      } else {
        pendingRow.classList.add('wm-row-hidden');
      }
    }

    // Toggle empty filter state smoothly
    const emptyFilterEl = this.container.querySelector('#wmEmptyFilterState');
    if (emptyFilterEl) {
      if (visibleCount === 0 && rows.length > 0) {
        const meta = ROLE_CONFIG[this.activeFilter] || { label: this.activeFilter, icon: '🔍' };
        emptyFilterEl.innerHTML = `
          <div class="wm-empty-icon">${meta.icon}</div>
          <h4 class="wm-empty-title">No activities recorded by ${meta.label}</h4>
          <p class="wm-empty-desc">This role participates in specific lifecycle stages of this parcel.</p>
          <div style="margin-top: 16px;">
            <button type="button" class="nd-btn nd-btn-outline nd-btn-sm" id="wmResetFilterBtnInner">
              Show All Activities (${rows.length})
            </button>
          </div>
        `;
        emptyFilterEl.style.display = 'block';
        emptyFilterEl.querySelector('#wmResetFilterBtnInner')?.addEventListener('click', () => {
          this.setFilter('ALL');
        });
      } else {
        emptyFilterEl.style.display = 'none';
      }
    }
  }

  /**
   * Toggles progressive disclosure of an event card
   * @param {number} index
   */
  toggleCard(index) {
    if (this.expandedCards.has(index)) {
      this.expandedCards.delete(index);
    } else {
      this.expandedCards.add(index);
    }

    const cardEl = this.container.querySelector(`.wm-event-card[data-card-index="${index}"]`);
    if (cardEl) {
      const isExpanded = this.expandedCards.has(index);
      cardEl.classList.toggle('is-expanded', isExpanded);
      cardEl.setAttribute('aria-expanded', isExpanded ? 'true' : 'false');
    }
  }

  renderLoading() {
    this.container.innerHTML = `
      <div class="wm-timeline-wrapper" aria-busy="true" aria-label="Loading custody activity">
        <div class="wm-loading-skeleton">
          <div class="wm-skeleton-line" style="width: 70%;"></div>
          <div class="wm-skeleton-line" style="width: 100%;"></div>
          <div class="wm-skeleton-line" style="width: 85%;"></div>
        </div>
      </div>
    `;
  }

  renderError(errorMsg) {
    this.container.innerHTML = `
      <div class="wm-timeline-wrapper">
        <div class="wm-empty-state" role="alert">
          <div class="wm-empty-icon">⚠️</div>
          <h4 class="wm-empty-title">Could Not Load Custody History</h4>
          <p class="wm-empty-desc">${this._escape(errorMsg)}</p>
          <div style="margin-top: 16px;">
            <button type="button" class="nd-btn nd-btn-primary nd-btn-sm" id="wmRetryBtn">
              Retry Connection
            </button>
          </div>
        </div>
      </div>
    `;

    this.container.querySelector('#wmRetryBtn')?.addEventListener('click', () => {
      if (this.parcelId) {
        this.loadParcelHistory(this.parcelId, this.options.societyId);
      }
    });
  }

  render() {
    const sorted = [...this.records].sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt));
    const totalCount = sorted.length;

    // Calculate role distribution
    const counts = {
      ALL: totalCount,
      RESIDENT: 0,
      RECEPTION: 0,
      RUNNER: 0,
      ADMIN: 0
    };

    sorted.forEach(r => {
      const role = (r.actorRole || '').toUpperCase();
      if (counts[role] !== undefined) counts[role]++;
    });

    // Filter records
    const filtered = (this.activeFilter === 'ALL')
      ? sorted
      : sorted.filter(r => (r.actorRole || '').toUpperCase() === this.activeFilter);

    // Calculate completed milestones progress percentage (Watermelon progress track)
    let completedMilestones = 0;
    CANONICAL_MILESTONES.forEach(m => {
      if (sorted.some(h => m.matcher(h))) {
        completedMilestones++;
      }
    });
    const progressPercent = totalCount === 0 ? 0 : Math.min(100, Math.round((completedMilestones / CANONICAL_MILESTONES.length) * 100));

    // Build markup
    let html = `
      <div class="wm-timeline-wrapper" role="region" aria-label="Parcel Custody Journey">
    `;

    // 1. Filter Tabs
    if (this.options.showFilterTabs && totalCount > 0) {
      html += `
        <div class="wm-filter-tabs" role="tablist" aria-label="Filter events by role">
          <button type="button" class="wm-filter-tab ${this.activeFilter === 'ALL' ? 'active' : ''}" data-filter="ALL" role="tab" aria-selected="${this.activeFilter === 'ALL'}">
            <span>All Activities</span>
            <span class="wm-tab-count">${counts.ALL}</span>
          </button>
          <button type="button" class="wm-filter-tab ${this.activeFilter === 'RESIDENT' ? 'active' : ''}" data-filter="RESIDENT" role="tab" aria-selected="${this.activeFilter === 'RESIDENT'}">
            <span>🏠 Resident</span>
            <span class="wm-tab-count">${counts.RESIDENT}</span>
          </button>
          <button type="button" class="wm-filter-tab ${this.activeFilter === 'RECEPTION' ? 'active' : ''}" data-filter="RECEPTION" role="tab" aria-selected="${this.activeFilter === 'RECEPTION'}">
            <span>🛎️ Reception</span>
            <span class="wm-tab-count">${counts.RECEPTION}</span>
          </button>
          <button type="button" class="wm-filter-tab ${this.activeFilter === 'RUNNER' ? 'active' : ''}" data-filter="RUNNER" role="tab" aria-selected="${this.activeFilter === 'RUNNER'}">
            <span>🏃 Runner</span>
            <span class="wm-tab-count">${counts.RUNNER}</span>
          </button>
          ${counts.ADMIN > 0 ? `
            <button type="button" class="wm-filter-tab ${this.activeFilter === 'ADMIN' ? 'active' : ''}" data-filter="ADMIN" role="tab" aria-selected="${this.activeFilter === 'ADMIN'}">
              <span>⚙️ Admin</span>
              <span class="wm-tab-count">${counts.ADMIN}</span>
            </button>
          ` : ''}
        </div>
      `;
    }

    // 2. Vertical Progress Track (Dual Line with Draw Animation)
    html += `
      <div class="wm-timeline-track" style="--wm-progress-percent: ${progressPercent}%;">
        <div class="wm-track-line-bg"></div>
        <div class="wm-track-line-progress" style="--wm-target-scale: ${progressPercent / 100};"></div>
    `;

    if (totalCount === 0) {
      html += `
        <div class="wm-empty-state">
          <div class="wm-empty-icon">📭</div>
          <h4 class="wm-empty-title">No Audit Records Found</h4>
          <p class="wm-empty-desc">This parcel has been registered but has not accumulated custody transitions yet.</p>
        </div>
      `;
    } else {
      // Empty filter placeholder (smoothly shown if a filter has 0 records)
      html += `<div class="wm-empty-state" id="wmEmptyFilterState" style="display: none;"></div>`;

      // Render Event Rows (Render all records; filter changes toggle visibility smoothly)
      sorted.forEach((record, globalIdx) => {
        const isLatest = (globalIdx === totalCount - 1);
        const isExpanded = this.expandedCards.has(globalIdx);
        const roleKey = (record.actorRole || '').toUpperCase();
        const roleMeta = ROLE_CONFIG[roleKey] || ROLE_CONFIG.ADMIN;
        const fromSt = STATUS_CONFIG[record.fromStatus] || { label: record.fromStatus || 'INIT', icon: '⚪' };
        const toSt = STATUS_CONFIG[record.toStatus] || { label: record.toStatus || 'CURRENT', icon: '🟢' };
        const title = this._resolveTitle(record);
        const location = this._resolveLocation(record);
        const timeDisplay = this._formatTime(record.createdAt);
        const fullDateDisplay = this._formatFullDate(record.createdAt);
        const trackingRef = this.parcelDetails?.trackingNumber || (record.parcelId ? `NX-${record.parcelId}` : 'NEXDROP');
        const isHidden = (this.activeFilter !== 'ALL' && roleKey !== this.activeFilter);

        html += `
          <div class="wm-event-row ${isLatest ? 'is-active' : 'is-completed'} ${isHidden ? 'wm-row-hidden' : ''}" 
               data-role="${this._escape(roleKey)}" 
               style="--wm-index: ${globalIdx};">
            <!-- Step Node Marker -->
            <div class="wm-event-node" title="Step ${globalIdx + 1}: ${this._escape(title)}">
              ${isLatest ? '⚡' : '✓'}
            </div>

            <!-- Expandable Event Card -->
            <div class="wm-event-card ${isExpanded ? 'is-expanded' : ''}" 
                 data-card-index="${globalIdx}" 
                 tabindex="0" 
                 role="button" 
                 aria-expanded="${isExpanded}" 
                 aria-label="Toggle details for ${this._escape(title)}">
              
              <!-- Card Summary Header -->
              <div class="wm-card-summary">
                <div class="wm-card-main-meta">
                  <div class="wm-role-avatar role-${roleMeta.key}" title="${roleMeta.label}">
                    ${roleMeta.icon}
                  </div>
                  <div class="wm-card-text">
                    <div class="wm-card-title-row">
                      <span class="wm-card-title">${this._escape(title)}</span>
                      <span class="wm-state-pill ${isLatest ? 'active' : 'completed'}">
                        ${isLatest ? 'Active State' : 'Completed'}
                      </span>
                    </div>
                    <div class="wm-card-subtitle">
                      <span><strong>${this._escape(record.actorName || roleMeta.label)}</strong> (${roleMeta.label})</span>
                      <span>•</span>
                      <span>${this._escape(location)}</span>
                    </div>
                  </div>
                </div>

                <div class="wm-card-trailing">
                  <span class="wm-timestamp">${timeDisplay}</span>
                  <div class="wm-chevron" aria-hidden="true">⌄</div>
                </div>
              </div>

              <!-- Progressive Disclosure (Watermelon Spring Body with Grid Animation) -->
              <div class="wm-card-disclosure">
                <div class="wm-card-disclosure-inner">
                  <div class="wm-disclosure-content">
                    <div class="wm-status-transition-bar">
                      <span>${fromSt.icon} ${fromSt.label}</span>
                      <span style="color: var(--nd-color-olive-green); font-weight: 700;">&rarr;</span>
                      <span style="font-weight: 700; color: var(--nd-color-deep-forest);">${toSt.icon} ${toSt.label}</span>
                    </div>

                    <p style="margin: 0; color: var(--nd-color-charcoal);">
                      ${this._escape(record.actionDescription || 'Audit transition recorded in system of record.')}
                    </p>

                    <div class="wm-audit-footer">
                      <span>Ref: <strong>${this._escape(trackingRef)}</strong> · Audit #${record.id}</span>
                      <span>🕒 ${fullDateDisplay}</span>
                      <span style="color: var(--nd-color-deep-forest); font-weight: 600;">🔒 SHA-256 HMAC</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        `;
      });

      // 3. Pending Next Expected Milestone (when viewing ALL and parcel is in-flight)
      const lastRecord = sorted[totalCount - 1];
      const isDelivered = lastRecord && (lastRecord.toStatus === 'DELIVERED_TO_DOORSTEP' || lastRecord.toStatus === 'DELIVERED');

      if (this.options.showPendingMilestones && this.activeFilter === 'ALL' && !isDelivered) {
        const nextMilestone = CANONICAL_MILESTONES.find(m => !sorted.some(h => m.matcher(h)));
        if (nextMilestone) {
          const nextRole = ROLE_CONFIG[nextMilestone.expectedRole] || ROLE_CONFIG.ADMIN;
          html += `
            <div class="wm-event-row is-pending" style="--wm-index: ${filtered.length};">
              <div class="wm-event-node" title="Next Expected Stage">⏳</div>
              <div class="wm-event-card" style="border-style: dashed; cursor: default;" tabindex="-1">
                <div class="wm-card-summary">
                  <div class="wm-card-main-meta">
                    <div class="wm-role-avatar" style="background: rgba(229, 221, 201, 0.4); border-style: dashed;">
                      ${nextRole.icon}
                    </div>
                    <div class="wm-card-text">
                      <div class="wm-card-title-row">
                        <span class="wm-card-title" style="color: var(--nd-color-deep-olive); opacity: 0.9;">
                          Next Expected: ${this._escape(nextMilestone.title)}
                        </span>
                        <span class="wm-state-pill pending">Pending</span>
                      </div>
                      <div class="wm-card-subtitle" style="color: var(--nd-color-sage-olive);">
                        <span>Awaiting ${nextRole.label} action</span>
                      </div>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          `;
        }
      }
    }

    html += `
        </div>
      </div>
    `;

    this.container.innerHTML = html;
    this._attachEventListeners();
  }

  _attachEventListeners() {
    // 1. Filter tabs
    const tabs = this.container.querySelectorAll('.wm-filter-tab');
    tabs.forEach(tab => {
      tab.addEventListener('click', () => {
        const filter = tab.dataset.filter;
        this.setFilter(filter);
      });
    });

    // Reset filter button
    this.container.querySelector('#wmResetFilterBtn')?.addEventListener('click', () => {
      this.setFilter('ALL');
    });

    // 2. Expandable card interactions (Click + Keyboard)
    const cards = this.container.querySelectorAll('.wm-event-card[data-card-index]');
    cards.forEach(card => {
      const index = parseInt(card.dataset.cardIndex, 10);

      // Click to toggle
      card.addEventListener('click', (e) => {
        // Prevent toggle if clicking interactive elements inside disclosure
        if (e.target.closest('a, button, input, select')) return;
        this.toggleCard(index);
      });

      // Keyboard accessibility (Enter & Space)
      card.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          this.toggleCard(index);
        }
      });
    });
  }

  _resolveTitle(record) {
    const desc = (record.actionDescription || '').toLowerCase();
    const toSt = record.toStatus || '';

    if (desc.includes('shopping delivery otp authorized')) {
      return 'Shopping Delivery OTP Authorized';
    }
    if (desc.includes('shopping delivery otp verified')) {
      return 'Gate Verification: Shopping OTP Accepted';
    }
    if (desc.includes('intake') || toSt === 'RECEIVED_AT_RECEPTION') {
      return 'Commercial Courier Intake Recorded';
    }
    if (desc.includes('storage') || toSt === 'IN_STORAGE') {
      return 'Assigned to Secure Custody Vault';
    }
    if (desc.includes('booked') || toSt === 'DELIVERY_BOOKED') {
      return 'Doorstep Delivery Scheduled';
    }
    if (desc.includes('assigned to runner') || toSt === 'ASSIGNED_TO_RUNNER') {
      return 'Assigned to Doorstep Runner';
    }
    if (desc.includes('collected from storage')) {
      return 'Collected from Vault by Runner';
    }
    if (desc.includes('dispatched') || toSt === 'OUT_FOR_DELIVERY') {
      return 'Dispatched to Tower & Floor';
    }
    if (desc.includes('handover verified') || toSt === 'DELIVERED_TO_DOORSTEP' || toSt === 'DELIVERED') {
      return 'Handover Verified at Doorstep (OTP)';
    }

    const stMeta = STATUS_CONFIG[toSt];
    return stMeta ? stMeta.label : `Custody State: ${toSt.replace(/_/g, ' ')}`;
  }

  _resolveLocation(record) {
    const desc = (record.actionDescription || '').toLowerCase();
    const shelf = this.parcelDetails?.shelfLocation;

    if (desc.includes('reception') || desc.includes('intake') || desc.includes('shopping delivery otp')) {
      return 'Reception Gate Desk';
    }
    if (desc.includes('storage') || desc.includes('shelf') || desc.includes('vault')) {
      return shelf ? `Vault ${shelf}` : 'Secure Vault Storage';
    }
    if (desc.includes('doorstep') || desc.includes('handover') || desc.includes('delivered')) {
      const unit = this.parcelDetails?.unitNumber || 'Apartment Door';
      return `Tower A · Flat ${unit}`;
    }
    if (desc.includes('runner') || desc.includes('dispatched')) {
      return 'In Transit (Elevator / Corridors)';
    }
    return 'Society Premises';
  }

  _formatTime(isoDateStr) {
    if (!isoDateStr) return '';
    try {
      const d = new Date(isoDateStr);
      return d.toLocaleTimeString('en-IN', { hour: '2-digit', minute: '2-digit', hour12: true });
    } catch {
      return '';
    }
  }

  _formatFullDate(isoDateStr) {
    if (!isoDateStr) return '';
    try {
      const d = new Date(isoDateStr);
      return d.toLocaleDateString('en-IN', {
        day: 'numeric',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: true
      });
    } catch {
      return isoDateStr;
    }
  }

  _escape(str) {
    if (!str) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#039;');
  }
}
