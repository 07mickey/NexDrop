/**
 * ============================================================================
 * NEXDROP CORE — IN-WEBSITE DEMO DETAILS & USAGE GUIDE
 * Live Presentation Walkthrough, Quick Role Switcher & 3D Synchronization
 * ============================================================================
 */

import { NexDropAPI } from './api.js';

export const DEMO_ROLES = [
  {
    role: 'RECEPTION',
    label: 'Front Desk Staff',
    name: 'Staff Desk',
    phone: '+919100000001',
    password: 'StaffPass123!',
    portalUrl: '../reception/dashboard.html',
    icon: '🛎️',
    color: '#0B2418',
    summary: 'Accepts incoming commercial couriers at gate bay, tags storage racks (RACK-B2), dispatches runs.'
  },
  {
    role: 'RESIDENT',
    label: 'Resident (Unit 304)',
    name: 'Vikram Sen',
    phone: '+919200000002',
    password: 'ResidentPass123!',
    portalUrl: '../resident/dashboard.html',
    icon: '🏠',
    color: '#0B2418',
    summary: 'Views held parcels (ND-PO-8821), pre-registers expected couriers, schedules evening doorstep runs.'
  },
  {
    role: 'RUNNER',
    label: 'Doorstep Delivery Runner',
    name: 'Ramesh Kumar',
    phone: '+919300000003',
    password: 'RunnerPass123!',
    portalUrl: '../delivery/dashboard.html',
    icon: '🏃',
    color: '#164E35',
    summary: 'Collects parcels from custody vault, rides elevator to Floor 3, verifies 4-digit doorstep OTP.'
  },
  {
    role: 'ADMIN',
    label: 'Society Manager & Admin',
    name: 'Society Manager',
    phone: '+919400000004',
    password: 'AdminPass123!',
    portalUrl: '../admin/dashboard.html',
    icon: '📊',
    color: '#302F27',
    summary: 'Monitors society-wide custody logs, staff rosters, delivery throughput, and security compliance.'
  }
];

export const DEMO_CANONICAL_MILESTONES = [
  {
    step: 1,
    title: 'Courier Arrival at Reception',
    expectedRole: 'RECEPTION',
    description: 'Commercial courier arrived at society gate. Reception staff scanned barcode at reception desk.',
    pendingHint: 'Awaiting commercial courier arrival and front desk intake scan.',
    matcher: (h) => (h.toStatus === 'RECEIVED_AT_RECEPTION' || h.fromStatus === 'EXPECTED' || /reception desk|intake scan|courier arrived|intake recorded/i.test(h.actionDescription))
  },
  {
    step: 2,
    title: 'Resident Authorized Shopping Delivery OTP',
    expectedRole: 'RESIDENT',
    description: 'Resident entered the e-commerce delivery OTP from the shopping app so reception could receive on their behalf.',
    pendingHint: 'Resident can authorize OTP in Resident Portal for automated courier acceptance.',
    matcher: (h) => /Shopping Delivery OTP authorized|OTP authorized/i.test(h.actionDescription)
  },
  {
    step: 3,
    title: 'Reception Verified Shopping OTP & Accepted Parcel',
    expectedRole: 'RECEPTION',
    description: 'Reception staff verified shopping OTP with courier driver and accepted parcel custody at security barrier.',
    pendingHint: 'Awaiting front desk staff to verify delegated OTP with courier driver.',
    matcher: (h) => /Shopping Delivery OTP verified|OTP verified at gate/i.test(h.actionDescription)
  },
  {
    step: 4,
    title: 'Parcel Assigned to Secure Storage',
    expectedRole: 'RECEPTION',
    description: 'Package transferred into 24/7 CCTV custody vault and slotted into secure shelf bin (e.g. RACK-B2).',
    pendingHint: 'Awaiting package placement into secure custody vault shelf rack.',
    matcher: (h) => (h.toStatus === 'READY_FOR_PICKUP' || /custody vault|Secured in storage|Secured on shelf|shelf bin/i.test(h.actionDescription))
  },
  {
    step: 5,
    title: 'Resident Booked Doorstep Delivery',
    expectedRole: 'RESIDENT',
    description: 'Resident selected preferred evening delivery window (18:00 - 20:00) via resident portal.',
    pendingHint: 'Log in as Resident to schedule an evening doorstep delivery slot.',
    matcher: (h) => (h.toStatus === 'SCHEDULED_FOR_DELIVERY' || /doorstep delivery requested|scheduled evening doorstep run|Doorstep delivery booked/i.test(h.actionDescription))
  },
  {
    step: 6,
    title: 'Runner Assigned',
    expectedRole: 'RECEPTION',
    description: 'Society delivery runner assigned to the floor manifest for batch doorstep transit.',
    pendingHint: 'Front desk or dispatch engine will assign an active delivery runner.',
    matcher: (h) => (h.toStatus === 'ASSIGNED' || /runner assigned/i.test(h.actionDescription))
  },
  {
    step: 7,
    title: 'Runner Collected Parcel & Elevator Transit',
    expectedRole: 'RUNNER',
    description: 'Runner retrieved package from vault, boarded smart elevator, and headed to resident floor.',
    pendingHint: 'Runner will collect package from vault and begin elevator ascent.',
    matcher: (h) => (h.toStatus === 'OUT_FOR_DELIVERY' || /collected package from vault|entered elevator|out for delivery/i.test(h.actionDescription))
  },
  {
    step: 8,
    title: 'Doorstep Handover & NEXDROP OTP Verified',
    expectedRole: 'RUNNER',
    description: 'Runner arrived at apartment door. Resident provided 4-digit handover OTP. Cryptographic check completed delivery.',
    pendingHint: 'Doorstep handover completes upon verification of resident 4-digit handover OTP.',
    matcher: (h) => (h.toStatus === 'DELIVERED_TO_DOORSTEP' || h.toStatus === 'DELIVERED' || /Doorstep handover completed|OTP verified successfully|delivered to doorstep/i.test(h.actionDescription))
  }
];

export const DEMO_WALKTHROUGH_STEPS = [
  {
    step: 1,
    title: 'Perimeter Courier Arrival & Intake',
    actor: 'Reception Concierge Desk',
    action: 'External courier (Amazon) halts at boom barrier. Front desk logs parcel ND-PO-8821 into Spring Boot.',
    stageIndex: 1,
    icon: '📦'
  },
  {
    step: 2,
    title: '24/7 CCTV Vault Shelf Custody',
    actor: 'Reception Staff',
    action: 'Parcel glides into high-security vault and is locked onto shelf bin RACK-B2. Push alert dispatched to resident.',
    stageIndex: 2,
    icon: '🗄️'
  },
  {
    step: 3,
    title: 'Resident Doorstep Run Booking',
    actor: 'Resident Vikram Sen (Unit 304)',
    action: 'Resident opens NexDrop mobile app, reviews held package on RACK-B2, and books tonight\'s delivery slot (18:00 - 20:00).',
    stageIndex: 3,
    icon: '📅'
  },
  {
    step: 4,
    title: 'Runner Custody Assignment',
    actor: 'Runner Ramesh Kumar',
    action: 'Dedicated society runner arrives at vault, scans shelf barcode, and collects package into verified runner custody.',
    stageIndex: 4,
    icon: '🚴'
  },
  {
    step: 5,
    title: 'Smart Elevator Transit & Handover',
    actor: 'Runner & Resident',
    action: 'Runner takes elevator to Floor 3. Resident provides 4-digit OTP. Instant cryptographic verification seals delivery!',
    stageIndex: 6,
    icon: '🔐'
  },
  {
    step: 6,
    title: 'Admin Telemetry & Immutable Audit',
    actor: 'Society Administrator',
    action: 'Society Manager inspects real-time 12-parcel inventory, runner manifests, and append-only audit trail.',
    stageIndex: 0,
    icon: '📈'
  }
];

/**
 * Injects and manages the Demo Guide Modal UI
 */
export function initDemoGuide() {
  if (document.getElementById('nexdropDemoGuideModal')) return;

  // Ensure Watermelon styles are loaded
  if (!document.getElementById('watermelonTimelineStylesheet')) {
    const link = document.createElement('link');
    link.id = 'watermelonTimelineStylesheet';
    link.rel = 'stylesheet';
    link.href = getRelativePath('css/watermelon-timeline.css');
    document.head.appendChild(link);
  }

  // 1. Create Modal Markup
  const modal = document.createElement('div');
  modal.id = 'nexdropDemoGuideModal';
  modal.className = 'demo-guide-modal-overlay';
  modal.innerHTML = `
    <div class="demo-guide-dialog">
      <div class="demo-guide-header">
        <div class="demo-guide-header-text">
          <span class="demo-guide-badge">College Presentation Mode</span>
          <h2 class="demo-guide-title">NEXDROP Interactive Demo Guide</h2>
          <p class="demo-guide-subtitle">Presentation walkthrough script, 1-click role switcher, and live 3D sync</p>
        </div>
        <button type="button" class="demo-guide-close" id="closeDemoGuideBtn" aria-label="Close Guide">&times;</button>
      </div>

      <!-- Navigation Tabs -->
      <div class="demo-guide-tabs">
        <button type="button" class="demo-tab-btn active" data-tab="roles">1. Role Quick-Switcher</button>
        <button type="button" class="demo-tab-btn" data-tab="walkthrough">2. 6-Step Presentation Script</button>
        <button type="button" class="demo-tab-btn" data-tab="security">3. Architecture & Security</button>
        <button type="button" class="demo-tab-btn" data-tab="history">4. Demo Parcel History</button>
      </div>

      <!-- Tab Content: Role Matrix -->
      <div class="demo-tab-pane active" id="paneRoles">
        <div class="demo-roles-grid">
          ${DEMO_ROLES.map(r => `
            <div class="demo-role-card" style="border-top: 3px solid ${r.color};">
              <div class="demo-role-header">
                <span class="demo-role-icon">${r.icon}</span>
                <div>
                  <h4 class="demo-role-name">${r.name}</h4>
                  <span class="demo-role-badge">${r.label}</span>
                </div>
              </div>
              <p class="demo-role-desc">${r.summary}</p>
              <div class="demo-creds-box">
                <div class="demo-cred-row">
                  <span class="cred-label">Phone:</span>
                  <code class="cred-val">${r.phone}</code>
                </div>
                <div class="demo-cred-row">
                  <span class="cred-label">Password:</span>
                  <code class="cred-val">${r.password}</code>
                </div>
              </div>
              <div class="demo-card-actions">
                <button type="button" class="demo-copy-btn" data-phone="${r.phone}" data-pass="${r.password}">
                  <span>📋</span> <span>Copy Creds</span>
                </button>
                <button type="button" class="demo-switch-btn" data-role="${r.role}" data-phone="${r.phone}" data-pass="${r.password}">
                  <span>Switch Role &rarr;</span>
                </button>
              </div>
            </div>
          `).join('')}
        </div>
      </div>

      <!-- Tab Content: 6-Step Guided Walkthrough Script -->
      <div class="demo-tab-pane" id="paneWalkthrough">
        <div class="demo-walkthrough-list">
          ${DEMO_WALKTHROUGH_STEPS.map(s => `
            <div class="demo-step-card">
              <div class="demo-step-num">${s.step}</div>
              <div class="demo-step-content">
                <div class="demo-step-header">
                  <span class="demo-step-title">${s.title}</span>
                  <span class="demo-step-actor">${s.actor}</span>
                </div>
                <p class="demo-step-desc">${s.action}</p>
              </div>
              <button type="button" class="demo-3d-btn" data-stage="${s.stageIndex}" title="Focus in 3D Scene">
                <span>🏙️</span> <span>View in 3D</span>
              </button>
            </div>
          `).join('')}
        </div>
      </div>

      <!-- Tab Content: Architecture & Security -->
      <div class="demo-tab-pane" id="paneSecurity">
        <div class="demo-security-grid">
          <div class="security-feature-card">
            <h4>🛡️ 100% Perimeter Containment</h4>
            <p>Commercial riders (Amazon, BlueDart, Flipkart) terminate at the society boom barrier. Direct unverified access to private residential elevators and corridors is physically blocked.</p>
          </div>
          <div class="security-feature-card">
            <h4>🔐 Salted OTP Cryptographic Handover</h4>
            <p>Resident generates a dynamic 4-digit PIN. The society runner must verify the code on their device, which triggers atomic transaction settlement in Spring Boot with SHA-256 HMAC.</p>
          </div>
          <div class="security-feature-card">
            <h4>📜 Append-Only Immutable Audit Log</h4>
            <p>Every custody transition (Intake, Storage, Booking, Dispatch, Handover) writes an immutable record to the MySQL <code>parcel_history</code> table protected by Hibernate <code>@Immutable</code>.</p>
          </div>
          <div class="security-feature-card">
            <h4>🏢 Multi-Tenant Society Scoping</h4>
            <p>All database queries and foreign key constraints enforce composite society scoping (<code>society_id + unit_id</code>), preventing cross-tenant and cross-resident data leakage (IDOR).</p>
          </div>
        </div>
      </div>

      <!-- Tab Content: 4. Live Demo Parcel History & Custody Audit Trail -->
      <div class="demo-tab-pane" id="paneHistory">
        <div class="demo-history-container">
          <!-- Top Controls: Parcel Selector & Actions -->
          <div class="demo-history-controls">
            <div class="demo-history-select-group">
              <label for="demoHistoryParcelSelect" class="demo-history-label">Select Demo Parcel:</label>
              <select id="demoHistoryParcelSelect" class="demo-history-select">
                <option value="235" selected>#235 — ND-PO-8821 (Flat 304, Vikram Sen • Vault Holding & Delegated Shopping OTPs)</option>
                <option value="237">#237 — ND-PO-8823 (Flat 304, Vikram Sen • Full 8-Stage Doorstep Delivered)</option>
                <option value="236">#236 — ND-PO-8822 (Flat 304, Vikram Sen • Evening Doorstep Run Scheduled)</option>
                <option value="241">#241 — ND-PO-6621 (Flat 201, Rohan Verma • Out for Delivery with Runner)</option>
                <option value="239">#239 — ND-PO-7711 (Flat 101, Ananya Sharma • Received at Gate Reception)</option>
                <option value="238">#238 — ND-PO-8824 (Flat 304, Vikram Sen • Pre-registered Expected Courier)</option>
              </select>
            </div>
            <div class="demo-history-custom-group">
              <input type="number" id="demoHistoryCustomId" class="demo-history-input" placeholder="ID #" min="1" aria-label="Custom Parcel ID" />
              <button type="button" class="demo-history-btn" id="demoHistoryLoadBtn">Load</button>
              <button type="button" class="demo-history-btn demo-history-refresh-btn" id="demoHistoryRefreshBtn" title="Fetch live audit records from Spring Boot">
                <span class="refresh-icon">↻</span> <span>Refresh</span>
              </button>
            </div>
          </div>

          <!-- Loading State -->
          <div class="demo-history-state" id="demoHistoryLoading" style="display: none;">
            <div class="demo-history-spinner"></div>
            <p>Fetching real-time custody history from Spring Boot API...</p>
          </div>

          <!-- Error State -->
          <div class="demo-history-state demo-history-error" id="demoHistoryError" style="display: none;">
            <span class="error-icon">⚠️</span>
            <p class="error-msg" id="demoHistoryErrorMsg">Could not load parcel history.</p>
            <button type="button" class="demo-history-btn" id="demoHistoryRetryBtn">Retry Fetch</button>
          </div>

          <!-- Parcel Content Container -->
          <div id="demoHistoryContent">
            <!-- Active Parcel Metadata Header -->
            <div class="demo-history-summary" id="demoHistorySummary"></div>

            <!-- Role Filter Bar -->
            <div class="demo-history-filter-bar">
              <span class="filter-bar-title">Filter by Role:</span>
              <div class="demo-role-filter-pills" id="demoHistoryRoleFilterPills">
                <button type="button" class="role-filter-pill active" data-role="ALL">
                  <span>All Activities</span>
                  <span class="pill-count" id="countAll">0</span>
                </button>
                <button type="button" class="role-filter-pill" data-role="RESIDENT">
                  <span>🏠 Resident</span>
                  <span class="pill-count" id="countResident">0</span>
                </button>
                <button type="button" class="role-filter-pill" data-role="RECEPTION">
                  <span>🛎️ Reception Staff</span>
                  <span class="pill-count" id="countReception">0</span>
                </button>
                <button type="button" class="role-filter-pill" data-role="RUNNER">
                  <span>🏃 Runner</span>
                  <span class="pill-count" id="countRunner">0</span>
                </button>
                <button type="button" class="role-filter-pill" data-role="ADMIN">
                  <span>📊 Admin</span>
                  <span class="pill-count" id="countAdmin">0</span>
                </button>
              </div>
            </div>

            <!-- Live Chronological Database Audit Log -->
            <div class="demo-history-timeline-section">
              <div class="demo-history-section-header">
                <div>
                  <h4 class="demo-history-section-title">Unified Staff & Resident Delivery Timeline</h4>
                  <p class="demo-history-section-subtitle">Chronological collaboration between Resident, Reception, and Runner from live MySQL audit records</p>
                </div>
                <span class="demo-history-pill-badge" id="demoHistoryRecordCount">0 records</span>
              </div>
              <div class="demo-history-timeline" id="demoHistoryTimeline"></div>
            </div>

            <!-- 8-Stage Standard Delivery SOP Pipeline -->
            <div class="demo-history-pipeline-section">
              <div class="demo-history-section-header">
                <div>
                  <h4 class="demo-history-section-title">8-Stage Standard Delivery Journey Overview</h4>
                  <p class="demo-history-section-subtitle">SOP status comparison: verified completed events vs pending stages</p>
                </div>
                <span class="demo-history-pill-badge" id="demoHistoryCompletionRatio">0 / 8 Stages Completed</span>
              </div>
              <div class="demo-history-pipeline" id="demoHistoryPipeline"></div>
            </div>
          </div>
        </div>
      </div>

      <!-- Footer -->
      <div class="demo-guide-footer">
        <span class="text-xs text-muted">Connected to Live MySQL 8.4 & Spring Boot 4.x on <code>http://localhost:8080</code></span>
        <button type="button" class="nd-btn nd-btn-secondary nd-btn-sm" id="dismissDemoGuideBtn">Close Guide</button>
      </div>
    </div>
  `;

  document.body.appendChild(modal);

  // 2. Wire Tab Navigation
  const tabBtns = modal.querySelectorAll('.demo-tab-btn');
  const tabPanes = modal.querySelectorAll('.demo-tab-pane');
  tabBtns.forEach(btn => {
    btn.addEventListener('click', () => {
      tabBtns.forEach(b => b.classList.remove('active'));
      tabPanes.forEach(p => p.classList.remove('active'));
      btn.classList.add('active');
      const tabName = btn.dataset.tab;
      const targetId = tabName === 'roles' ? 'paneRoles'
        : (tabName === 'walkthrough' ? 'paneWalkthrough'
        : (tabName === 'security' ? 'paneSecurity' : 'paneHistory'));
      document.getElementById(targetId)?.classList.add('active');

      if (tabName === 'history') {
        loadDemoHistory();
      }
    });
  });

  // Wire Demo History Controls
  const parcelSelect = modal.querySelector('#demoHistoryParcelSelect');
  const customIdInput = modal.querySelector('#demoHistoryCustomId');
  const loadCustomBtn = modal.querySelector('#demoHistoryLoadBtn');
  const refreshBtn = modal.querySelector('#demoHistoryRefreshBtn');
  const retryBtn = modal.querySelector('#demoHistoryRetryBtn');

  if (parcelSelect) {
    parcelSelect.addEventListener('change', () => {
      loadDemoHistory(parseInt(parcelSelect.value, 10));
    });
  }

  if (loadCustomBtn && customIdInput) {
    loadCustomBtn.addEventListener('click', () => {
      const val = parseInt(customIdInput.value.trim(), 10);
      if (val && !isNaN(val)) {
        loadDemoHistory(val);
      } else {
        alert('Please enter a valid parcel ID number.');
      }
    });
    customIdInput.addEventListener('keydown', (e) => {
      if (e.key === 'Enter') {
        loadCustomBtn.click();
      }
    });
  }

  if (refreshBtn) {
    refreshBtn.addEventListener('click', () => {
      const currentVal = customIdInput?.value?.trim() ? parseInt(customIdInput.value.trim(), 10) : (parcelSelect ? parseInt(parcelSelect.value, 10) : 235);
      loadDemoHistory(currentVal);
    });
  }

  if (retryBtn) {
    retryBtn.addEventListener('click', () => {
      const currentVal = customIdInput?.value?.trim() ? parseInt(customIdInput.value.trim(), 10) : (parcelSelect ? parseInt(parcelSelect.value, 10) : 235);
      loadDemoHistory(currentVal);
    });
  }

  // 3. Demo History Fetch & Render Functions
  let activeHistoryParcelId = 235;
  let currentHistoryList = [];
  let currentParcelDetails = null;
  let currentRoleFilter = 'ALL';

  // Wire Role Filter Buttons (smooth CSS toggle without innerHTML rebuild)
  modal.querySelectorAll('.role-filter-pill').forEach(btn => {
    btn.addEventListener('click', () => {
      const role = btn.dataset.role || 'ALL';
      setDemoHistoryFilter(role);
    });
  });

  function setDemoHistoryFilter(roleKey = 'ALL') {
    currentRoleFilter = (roleKey || 'ALL').toUpperCase();
    modal.querySelectorAll('.role-filter-pill').forEach(b => {
      const isSel = (b.dataset.role || '').toUpperCase() === currentRoleFilter;
      b.classList.toggle('active', isSel);
      b.setAttribute('aria-selected', isSel ? 'true' : 'false');
    });

    const timelineEl = modal.querySelector('#demoHistoryTimeline');
    const countBadge = modal.querySelector('#demoHistoryRecordCount');
    if (!timelineEl) return;

    const rows = timelineEl.querySelectorAll('.wm-event-row[data-role]');
    let visibleCount = 0;
    rows.forEach(row => {
      const rRole = (row.dataset.role || '').toUpperCase();
      const show = (currentRoleFilter === 'ALL' || rRole === currentRoleFilter);
      if (show) {
        row.classList.remove('wm-row-hidden');
        visibleCount++;
      } else {
        row.classList.add('wm-row-hidden');
      }
    });

    const pendingRow = timelineEl.querySelector('.wm-event-row.is-pending');
    if (pendingRow) {
      if (currentRoleFilter === 'ALL') {
        pendingRow.classList.remove('wm-row-hidden');
      } else {
        pendingRow.classList.add('wm-row-hidden');
      }
    }

    if (countBadge) {
      countBadge.textContent = currentRoleFilter === 'ALL'
        ? `${rows.length} total database records`
        : `${visibleCount} of ${rows.length} records (${currentRoleFilter})`;
    }

    const emptyFilterEl = timelineEl.querySelector('#demoEmptyFilterState');
    if (emptyFilterEl) {
      if (visibleCount === 0 && rows.length > 0) {
        const roleMeta = getRoleMeta(currentRoleFilter);
        emptyFilterEl.innerHTML = `
          <div class="empty-icon">${roleMeta.icon}</div>
          <h4>No activities recorded by ${roleMeta.label} for this parcel</h4>
          <p>This role interacts at specific lifecycle phases (for example, Runner actions appear once a doorstep run is scheduled and dispatched).</p>
          <button type="button" class="demo-history-btn" id="resetRoleFilterBtnInner">Show All Activities (${rows.length})</button>
        `;
        emptyFilterEl.style.display = 'block';
        emptyFilterEl.querySelector('#resetRoleFilterBtnInner')?.addEventListener('click', () => {
          setDemoHistoryFilter('ALL');
        });
      } else {
        emptyFilterEl.style.display = 'none';
      }
    }
  }

  async function loadDemoHistory(parcelIdToLoad) {
    const parcelId = parcelIdToLoad || (parcelSelect ? parseInt(parcelSelect.value, 10) : 235);
    activeHistoryParcelId = parcelId;

    const loadingEl = modal.querySelector('#demoHistoryLoading');
    const errorEl = modal.querySelector('#demoHistoryError');
    const errorMsgEl = modal.querySelector('#demoHistoryErrorMsg');
    const contentEl = modal.querySelector('#demoHistoryContent');
    const summaryEl = modal.querySelector('#demoHistorySummary');
    const pipelineEl = modal.querySelector('#demoHistoryPipeline');
    const timelineEl = modal.querySelector('#demoHistoryTimeline');
    const ratioBadge = modal.querySelector('#demoHistoryCompletionRatio');
    const countBadge = modal.querySelector('#demoHistoryRecordCount');

    if (!loadingEl || !contentEl) return;

    loadingEl.style.display = 'flex';
    errorEl.style.display = 'none';
    contentEl.style.display = 'none';

    try {
      // Ensure we have a valid auth token; if not logged in (e.g. landing page), transparently login with demo staff credentials
      const token = localStorage.getItem('nexdrop_access_token') || sessionStorage.getItem('nexdrop_access_token');
      if (!token) {
        await NexDropAPI.auth.login('+919100000001', 'StaffPass123!', 1);
      }

      let details = null;
      let historyList = [];

      try {
        [details, historyList] = await Promise.all([
          NexDropAPI.parcels.getParcelDetails(parcelId, 1).catch(() => null),
          NexDropAPI.parcels.getParcelHistory(parcelId, 1)
        ]);
      } catch (err) {
        // If 401 / 403 or token expired, re-auth as staff and retry once
        if (err.message && (err.message.includes('Authentication') || err.message.includes('401') || err.message.includes('expired'))) {
          await NexDropAPI.auth.login('+919100000001', 'StaffPass123!', 1);
          [details, historyList] = await Promise.all([
            NexDropAPI.parcels.getParcelDetails(parcelId, 1).catch(() => null),
            NexDropAPI.parcels.getParcelHistory(parcelId, 1)
          ]);
        } else {
          throw err;
        }
      }

      if (!Array.isArray(historyList)) {
        historyList = [];
      }

      currentHistoryList = historyList;
      currentParcelDetails = details;
      currentRoleFilter = 'ALL';

      // Reset filter pills to "All Activities"
      modal.querySelectorAll('.role-filter-pill').forEach(b => {
        b.classList.toggle('active', b.dataset.role === 'ALL');
      });

      // Render Summary Banner with Role Collaboration
      renderParcelSummary(summaryEl, parcelId, details, historyList);

      // Render Chronological Database Audit Log (Multi-role Unified Timeline)
      renderTimeline(timelineEl, countBadge, historyList, details, currentRoleFilter);

      // Render 8-Stage SOP Overview
      renderPipeline(pipelineEl, ratioBadge, historyList);

      loadingEl.style.display = 'none';
      contentEl.style.display = 'block';

    } catch (err) {
      console.error('Demo history fetch error:', err);
      loadingEl.style.display = 'none';
      contentEl.style.display = 'none';
      errorEl.style.display = 'flex';
      if (errorMsgEl) {
        errorMsgEl.textContent = `Could not load parcel #${parcelId}: ${err.message || 'Server error'}. Please verify Spring Boot is running or select another demo parcel.`;
      }
    }
  }

  function renderParcelSummary(summaryEl, parcelId, details, historyList) {
    if (!summaryEl) return;
    const tracking = details?.trackingNumber || (historyList.length > 0 ? `Parcel #${parcelId}` : `#${parcelId}`);
    const resident = details ? `${details.residentName || 'Resident'} (Flat ${details.unitNumber || '304'})` : 'Flat 304 (Vikram Sen)';
    const courier = details?.courierPartner || 'Commercial Courier';
    const item = details?.itemDescription || 'Residential Delivery Package';
    const rawStatus = details?.status || (historyList.length > 0 ? historyList[historyList.length - 1].toStatus : 'UNKNOWN');
    const statusInfo = formatStatus(rawStatus);
    const shelf = details?.holdingLocation || 'RACK-B2';

    // Calculate role breakdown
    const roleCounts = {};
    historyList.forEach(r => {
      const ro = (r.actorRole || 'SYSTEM').toUpperCase();
      roleCounts[ro] = (roleCounts[ro] || 0) + 1;
    });

    const collaborationPills = [
      roleCounts.RESIDENT ? `<span class="collab-pill resident">🏠 Resident (${roleCounts.RESIDENT})</span>` : '',
      roleCounts.RECEPTION ? `<span class="collab-pill reception">🛎️ Reception (${roleCounts.RECEPTION})</span>` : '',
      roleCounts.RUNNER ? `<span class="collab-pill runner">🏃 Runner (${roleCounts.RUNNER})</span>` : '',
      roleCounts.ADMIN ? `<span class="collab-pill admin">📊 Admin (${roleCounts.ADMIN})</span>` : ''
    ].filter(Boolean).join('');

    summaryEl.innerHTML = `
      <div class="demo-summary-card">
        <div class="demo-summary-main">
          <div class="demo-summary-code-row">
            <span class="demo-summary-badge">${escapeHtml(courier)}</span>
            <span class="demo-summary-tracking">${escapeHtml(tracking)}</span>
            <span class="demo-status-pill ${statusInfo.className}">${statusInfo.icon} ${escapeHtml(statusInfo.label)}</span>
          </div>
          <p class="demo-summary-desc">${escapeHtml(item)}</p>
        </div>
        <div class="demo-summary-details">
          <div class="demo-summary-col">
            <span class="summary-col-label">Recipient Unit</span>
            <span class="summary-col-val">🏠 ${escapeHtml(resident)}</span>
          </div>
          <div class="demo-summary-col">
            <span class="summary-col-label">Current Vault Location</span>
            <span class="summary-col-val">🗄️ ${escapeHtml(shelf)}</span>
          </div>
          <div class="demo-summary-col">
            <span class="summary-col-label">Security Audit Seal</span>
            <span class="summary-col-val text-success">🔒 Immutable (@Immutable)</span>
          </div>
        </div>
        <div class="demo-summary-collab-row">
          <span class="collab-label">Role Collaboration:</span>
          <div class="collab-pills">${collaborationPills || '<span class="text-xs text-muted">Awaiting initial role actions</span>'}</div>
        </div>
      </div>
    `;
  }

  function renderPipeline(pipelineEl, ratioBadge, historyList) {
    if (!pipelineEl) return;

    let completedCount = 0;
    const stagesHtml = DEMO_CANONICAL_MILESTONES.map((milestone) => {
      // Find matching real history record (search chronologically)
      const matchingRecord = historyList.find(h => milestone.matcher(h));
      const isCompleted = !!matchingRecord;
      if (isCompleted) completedCount++;

      if (isCompleted) {
        const timeStr = formatDateTime(matchingRecord.createdAt);
        const roleMeta = getRoleMeta(matchingRecord.actorRole);
        return `
          <div class="pipeline-step completed">
            <div class="pipeline-step-icon">✔</div>
            <div class="pipeline-step-body">
              <div class="pipeline-step-top">
                <span class="pipeline-step-title">${milestone.step}. ${escapeHtml(milestone.title)}</span>
                <span class="pipeline-status-badge completed">✔ Verified Completed</span>
              </div>
              <p class="pipeline-step-desc">${escapeHtml(matchingRecord.actionDescription || milestone.description)}</p>
              <div class="pipeline-step-meta">
                <span class="meta-actor">${roleMeta.icon} <strong>${escapeHtml(matchingRecord.actorName || roleMeta.label)}</strong> (${roleMeta.label})</span>
                <span class="meta-time">🕒 ${escapeHtml(timeStr)}</span>
                <span class="meta-seal">DB Audit #${matchingRecord.id}</span>
              </div>
            </div>
          </div>
        `;
      } else {
        const roleMeta = getRoleMeta(milestone.expectedRole);
        return `
          <div class="pipeline-step pending">
            <div class="pipeline-step-icon">⏳</div>
            <div class="pipeline-step-body">
              <div class="pipeline-step-top">
                <span class="pipeline-step-title">${milestone.step}. ${escapeHtml(milestone.title)}</span>
                <span class="pipeline-status-badge pending">⏳ Pending Stage (Awaiting Action)</span>
              </div>
              <p class="pipeline-step-desc">${escapeHtml(milestone.description)}</p>
              <div class="pipeline-step-meta">
                <span class="meta-actor text-muted">${roleMeta.icon} ${roleMeta.label}</span>
                <span class="meta-hint">💡 ${escapeHtml(milestone.pendingHint)}</span>
              </div>
            </div>
          </div>
        `;
      }
    }).join('');

    pipelineEl.innerHTML = stagesHtml;
    if (ratioBadge) {
      ratioBadge.textContent = `${completedCount} / ${DEMO_CANONICAL_MILESTONES.length} Stages Completed`;
      ratioBadge.className = `demo-history-pill-badge ${completedCount === 8 ? 'completed' : ''}`;
    }
  }

  function renderTimeline(timelineEl, countBadge, historyList, details, activeRoleFilter = 'ALL') {
    if (!timelineEl) return;

    // Calculate role counts for filter pills
    const counts = {
      ALL: historyList.length,
      RESIDENT: 0,
      RECEPTION: 0,
      RUNNER: 0,
      ADMIN: 0
    };
    historyList.forEach(r => {
      const ro = (r.actorRole || '').toUpperCase();
      if (counts[ro] !== undefined) counts[ro]++;
    });

    const cAll = modal.querySelector('#countAll');
    const cRes = modal.querySelector('#countResident');
    const cRec = modal.querySelector('#countReception');
    const cRun = modal.querySelector('#countRunner');
    const cAdm = modal.querySelector('#countAdmin');
    if (cAll) cAll.textContent = counts.ALL;
    if (cRes) cRes.textContent = counts.RESIDENT;
    if (cRec) cRec.textContent = counts.RECEPTION;
    if (cRun) cRun.textContent = counts.RUNNER;
    if (cAdm) cAdm.textContent = counts.ADMIN;

    if (!historyList || historyList.length === 0) {
      if (countBadge) countBadge.textContent = '0 records';
      timelineEl.innerHTML = `
        <div class="history-empty-state">
          <span class="empty-icon">📭</span>
          <h4>No Audit Records Found</h4>
          <p>This parcel has been registered but has not accumulated custody transitions yet.</p>
        </div>
      `;
      return;
    }

    // Sort chronologically ascending (oldest first, exact journey)
    const sorted = [...historyList].sort((a, b) => new Date(a.createdAt) - new Date(b.createdAt));
    const firstCreatedAt = sorted[0]?.createdAt;
    const tracking = details?.trackingNumber || (sorted.length > 0 ? `Parcel #${sorted[0].parcelId}` : 'ND-PO-8821');

    // Count matching records for active role filter
    let visibleCount = 0;
    sorted.forEach(r => {
      const rRole = (r.actorRole || '').toUpperCase();
      if (activeRoleFilter === 'ALL' || rRole === activeRoleFilter) {
        visibleCount++;
      }
    });

    if (countBadge) {
      countBadge.textContent = activeRoleFilter === 'ALL'
        ? `${sorted.length} total database records`
        : `${visibleCount} of ${sorted.length} records (${activeRoleFilter})`;
    }

    // Calculate completed milestones progress percentage for the continuous progress line
    let completedMilestones = 0;
    DEMO_CANONICAL_MILESTONES.forEach(m => {
      if (sorted.some(h => m.matcher(h))) completedMilestones++;
    });
    const progressPercent = sorted.length === 0 ? 0 : Math.min(100, Math.round((completedMilestones / DEMO_CANONICAL_MILESTONES.length) * 100));

    const rowsHtml = sorted.map((record, globalIdx) => {
      const isLatest = (globalIdx === sorted.length - 1);
      const fromSt = formatStatus(record.fromStatus);
      const toSt = formatStatus(record.toStatus);
      const timeStr = formatDateTime(record.createdAt);
      const roleMeta = getRoleMeta(record.actorRole);
      const roleKey = (roleMeta.roleKey || record.actorRole || 'ADMIN').toUpperCase();
      const isHidden = (activeRoleFilter !== 'ALL' && roleKey !== activeRoleFilter);
      const eventTitle = resolveEventTitle(record);
      const locationInfo = resolveEventLocation(record, details);
      // Expand latest card by default
      const isExpanded = isLatest;

      return `
        <div class="wm-event-row ${isLatest ? 'is-active' : 'is-completed'} ${isHidden ? 'wm-row-hidden' : ''}" 
             data-role="${roleKey}" 
             style="--wm-index: ${globalIdx};">
          <!-- Step Node Marker -->
          <div class="wm-event-node" title="Step ${globalIdx + 1}: ${escapeHtml(eventTitle)}">
            ${isLatest ? '⚡' : '✓'}
          </div>

          <!-- Expandable Event Card (Watermelon Pattern) -->
          <div class="wm-event-card ${isExpanded ? 'is-expanded' : ''}" 
               data-wm-card="${globalIdx}" 
               tabindex="0" 
               role="button" 
               aria-expanded="${isExpanded}" 
               aria-label="Toggle details for ${escapeHtml(eventTitle)}">
            
            <!-- Summary Header -->
            <div class="wm-card-summary">
              <div class="wm-card-main-meta">
                <div class="wm-role-avatar role-${(roleMeta.roleKey || 'admin').toLowerCase()}" title="${roleMeta.label}">
                  ${roleMeta.icon}
                </div>
                <div class="wm-card-text">
                  <div class="wm-card-title-row">
                    <span class="wm-card-title">${escapeHtml(eventTitle)}</span>
                    <span class="wm-state-pill ${isLatest ? 'active' : 'completed'}">
                      ${isLatest ? 'Active State' : 'Completed'}
                    </span>
                  </div>
                  <div class="wm-card-subtitle">
                    <span><strong>${escapeHtml(record.actorName || roleMeta.label)}</strong> (${roleMeta.label})</span>
                    <span>•</span>
                    <span>${escapeHtml(locationInfo)}</span>
                  </div>
                </div>
              </div>

              <div class="wm-card-trailing">
                <span class="wm-timestamp">${escapeHtml(timeStr)}</span>
                <div class="wm-chevron" aria-hidden="true">⌄</div>
              </div>
            </div>

            <!-- Progressive Disclosure Body with Grid-based animation wrapper -->
            <div class="wm-card-disclosure">
              <div class="wm-card-disclosure-inner">
                <div class="wm-disclosure-content">
                  <div class="wm-status-transition-bar">
                    <span>${fromSt.icon} ${fromSt.label}</span>
                    <span style="color: var(--nd-color-deep-forest); font-weight: 700;">&rarr;</span>
                    <span style="font-weight: 700; color: var(--nd-color-deep-olive);">${toSt.icon} ${toSt.label}</span>
                  </div>

                  <p style="margin: 0; color: var(--nd-color-charcoal);">
                    ${escapeHtml(record.actionDescription || 'Audit transition recorded in system of record.')}
                  </p>

                  <div class="wm-audit-footer">
                    <span>Ref: <strong>${escapeHtml(tracking)}</strong> · Audit #${record.id}</span>
                    <span>🔒 Hibernate @Immutable · SHA-256 HMAC</span>
                  </div>
                </div>
              </div>
            </div>
          </div>
        </div>
      `;
    }).join('');

    // If displaying ALL and parcel is not yet delivered to doorstep, show next pending lifecycle step preview
    let pendingNextHtml = '';
    const lastRecord = sorted[sorted.length - 1];
    const isFullyDelivered = lastRecord && (lastRecord.toStatus === 'DELIVERED_TO_DOORSTEP' || lastRecord.toStatus === 'DELIVERED');

    if (!isFullyDelivered) {
      const nextMilestone = DEMO_CANONICAL_MILESTONES.find(m => !sorted.some(h => m.matcher(h)));
      if (nextMilestone) {
        const nextRoleMeta = getRoleMeta(nextMilestone.expectedRole);
        const isPendingHidden = (activeRoleFilter !== 'ALL');
        pendingNextHtml = `
          <div class="wm-event-row is-pending ${isPendingHidden ? 'wm-row-hidden' : ''}" style="--wm-index: ${sorted.length};">
            <div class="wm-event-node" title="Next Expected Stage">⏳</div>
            <div class="wm-event-card" style="border-style: dashed; cursor: default;" tabindex="-1">
              <div class="wm-card-summary">
                <div class="wm-card-main-meta">
                  <div class="wm-role-avatar" style="background: rgba(229, 221, 201, 0.4); border-style: dashed;">
                    ${nextRoleMeta.icon}
                  </div>
                  <div class="wm-card-text">
                    <div class="wm-card-title-row">
                      <span class="wm-card-title" style="color: var(--nd-color-deep-olive); opacity: 0.9;">
                        Next Expected: ${escapeHtml(nextMilestone.title)}
                      </span>
                      <span class="wm-state-pill pending">Pending</span>
                    </div>
                    <div class="wm-card-subtitle" style="color: var(--nd-color-sage-olive);">
                      <span>Awaiting action from ${nextRoleMeta.label}</span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </div>
        `;
      }
    }

    const emptyFilterHtml = `
      <div class="wm-empty-filter-state" id="demoEmptyFilterState" style="${visibleCount === 0 && sorted.length > 0 ? 'display: block;' : 'display: none;'}">
        <div class="empty-icon">${getRoleMeta(activeRoleFilter).icon}</div>
        <h4>No activities recorded by ${getRoleMeta(activeRoleFilter).label} for this parcel</h4>
        <p>This role interacts at specific lifecycle phases (for example, Runner actions appear once a doorstep run is scheduled and dispatched).</p>
        <button type="button" class="demo-history-btn" id="resetRoleFilterBtnInner">Show All Activities (${sorted.length})</button>
      </div>
    `;

    timelineEl.innerHTML = `
      <div class="wm-timeline-track" style="--wm-progress-percent: ${progressPercent}%; --wm-target-scale: ${(progressPercent / 100).toFixed(4)};">
        <div class="wm-track-line-bg"></div>
        <div class="wm-track-line-progress" style="--wm-target-scale: ${(progressPercent / 100).toFixed(4)};"></div>
        ${rowsHtml}
        ${pendingNextHtml}
        ${emptyFilterHtml}
      </div>
    `;

    timelineEl.querySelector('#resetRoleFilterBtnInner')?.addEventListener('click', () => {
      setDemoHistoryFilter('ALL');
    });

    // Wire Card Expand / Collapse
    timelineEl.querySelectorAll('.wm-event-card[data-wm-card]').forEach(card => {
      card.addEventListener('click', (e) => {
        if (e.target.closest('a, button, input')) return;
        const expanded = card.classList.toggle('is-expanded');
        card.setAttribute('aria-expanded', expanded ? 'true' : 'false');
      });
      card.addEventListener('keydown', (e) => {
        if (e.key === 'Enter' || e.key === ' ') {
          e.preventDefault();
          const expanded = card.classList.toggle('is-expanded');
          card.setAttribute('aria-expanded', expanded ? 'true' : 'false');
        }
      });
    });
  }

  function resolveEventTitle(record) {
    const desc = (record.actionDescription || '').toLowerCase();
    const toSt = record.toStatus || '';

    if (desc.includes('shopping delivery otp authorized')) {
      return 'Resident Authorized Shopping Delivery OTP';
    }
    if (desc.includes('shopping delivery otp verified')) {
      return 'Courier Shopping OTP Verified & Accepted at Gate';
    }
    if (desc.includes('intake scan') || desc.includes('intake recorded') || toSt === 'RECEIVED_AT_RECEPTION') {
      return 'Commercial Courier Perimeter Intake Scan';
    }
    if (desc.includes('slotted into shelf') || desc.includes('secured in storage') || desc.includes('secured on shelf') || toSt === 'READY_FOR_PICKUP') {
      return 'Secure Custody Vault Shelf Allocation';
    }
    if (desc.includes('doorstep delivery requested') || desc.includes('scheduled evening') || toSt === 'SCHEDULED_FOR_DELIVERY') {
      return 'Resident Booked Evening Doorstep Delivery Slot';
    }
    if (desc.includes('collected package') || desc.includes('entered elevator') || toSt === 'OUT_FOR_DELIVERY') {
      return 'Runner Vault Collection & Smart Elevator Ascent';
    }
    if (desc.includes('doorstep handover completed') || desc.includes('handover completed') || toSt === 'DELIVERED_TO_DOORSTEP' || toSt === 'DELIVERED') {
      return 'Doorstep Handover & 4-Digit Handover OTP Verified';
    }
    if (toSt === 'EXPECTED') {
      return 'Incoming Courier Pre-Registration';
    }
    if (toSt === 'RETURNED_TO_STORAGE') {
      return 'Package Returned to Secure Vault Storage';
    }
    return `${record.actorRole || 'System'} Action: ${formatStatus(toSt).label}`;
  }

  function resolveEventLocation(record, parcelDetails) {
    const desc = (record.actionDescription || '').toLowerCase();
    const toSt = record.toStatus || '';
    const holdingLoc = parcelDetails?.holdingLocation || 'RACK-B2';
    const unitNum = parcelDetails?.unitNumber || '304';

    if (desc.includes('doorstep handover') || desc.includes('handover completed') || toSt === 'DELIVERED_TO_DOORSTEP' || toSt === 'DELIVERED') {
      return `📍 Floor 3 Corridor • Door ${unitNum}`;
    }
    if (desc.includes('elevator') || desc.includes('collected package') || toSt === 'OUT_FOR_DELIVERY') {
      return '📍 Smart Elevator Tower (Shaft B)';
    }
    if (desc.includes('doorstep delivery requested') || desc.includes('scheduled evening') || toSt === 'SCHEDULED_FOR_DELIVERY') {
      return `📍 Resident Portal • Unit ${unitNum}`;
    }
    if (desc.includes('shopping delivery otp authorized')) {
      return `📍 Resident App • Unit ${unitNum}`;
    }
    if (desc.includes('shopping delivery otp verified')) {
      return '📍 Perimeter Commercial Courier Gate';
    }
    if (desc.includes('vault') || desc.includes('rack') || desc.includes('shelf') || toSt === 'READY_FOR_PICKUP') {
      return `📍 24/7 CCTV Custody Vault (${holdingLoc})`;
    }
    if (desc.includes('gate') || desc.includes('intake scan') || desc.includes('intake recorded') || toSt === 'RECEIVED_AT_RECEPTION') {
      return '📍 Society Gate Reception Bay';
    }
    if (record.actorRole === 'RESIDENT') {
      return `📍 Resident Unit ${unitNum}`;
    }
    if (record.actorRole === 'RECEPTION') {
      return '📍 Ground Floor Concierge Desk';
    }
    if (record.actorRole === 'RUNNER') {
      return '📍 Building Internal Corridor';
    }
    return '📍 Society Premises';
  }

  function getRoleMeta(role) {
    switch ((role || '').toUpperCase()) {
      case 'RESIDENT':
        return {
          roleKey: 'RESIDENT',
          label: 'Resident',
          icon: '🏠',
          color: '#0B2418',
          bg: 'rgba(11, 36, 24, 0.12)',
          border: 'rgba(11, 36, 24, 0.3)'
        };
      case 'RECEPTION':
        return {
          roleKey: 'RECEPTION',
          label: 'Reception Staff',
          icon: '🛎️',
          color: '#0B2418',
          bg: 'rgba(11, 36, 24, 0.12)',
          border: 'rgba(11, 36, 24, 0.3)'
        };
      case 'RUNNER':
        return {
          roleKey: 'RUNNER',
          label: 'Doorstep Runner',
          icon: '🏃',
          color: '#164E35',
          bg: 'rgba(22, 78, 53, 0.15)',
          border: 'rgba(22, 78, 53, 0.35)'
        };
      case 'ADMIN':
        return {
          roleKey: 'ADMIN',
          label: 'Society Admin',
          icon: '📊',
          color: '#302F27',
          bg: 'rgba(48, 47, 39, 0.1)',
          border: 'rgba(48, 47, 39, 0.25)'
        };
      default:
        return {
          roleKey: 'SYSTEM',
          label: 'System Audit',
          icon: '⚙️',
          color: '#0B2418',
          bg: 'rgba(11, 36, 24, 0.1)',
          border: 'rgba(11, 36, 24, 0.25)'
        };
    }
  }

  function getRelativeTimeBadge(currentIso, firstIso, idx) {
    if (idx === 0) return '🏁 Initial Intake Event';
    try {
      const cur = new Date(currentIso).getTime();
      const first = new Date(firstIso).getTime();
      const diffMs = cur - first;
      if (isNaN(diffMs) || diffMs < 0) return 'Sequential milestone';
      const diffMins = Math.round(diffMs / 60000);
      if (diffMins < 1) return '< 1m after intake';
      if (diffMins < 60) return `+${diffMins}m after intake`;
      const hrs = Math.floor(diffMins / 60);
      const mins = diffMins % 60;
      return `+${hrs}h ${mins > 0 ? mins + 'm ' : ''}after intake`;
    } catch {
      return 'Sequential milestone';
    }
  }

  function formatStatus(status) {
    switch (status) {
      case 'EXPECTED':
        return { label: 'Expected Courier', icon: '📦', className: 'status-expected' };
      case 'RECEIVED_AT_RECEPTION':
        return { label: 'Received at Gate Desk', icon: '🛎️', className: 'status-reception' };
      case 'READY_FOR_PICKUP':
        return { label: 'In Custody Vault (RACK-B2)', icon: '🗄️', className: 'status-ready' };
      case 'SCHEDULED_FOR_DELIVERY':
        return { label: 'Doorstep Run Booked', icon: '📅', className: 'status-scheduled' };
      case 'ASSIGNED':
        return { label: 'Runner Assigned', icon: '🚴', className: 'status-assigned' };
      case 'OUT_FOR_DELIVERY':
        return { label: 'In Elevator Transit', icon: '🏃', className: 'status-transit' };
      case 'DELIVERED_TO_DOORSTEP':
      case 'DELIVERED':
        return { label: 'Doorstep Delivered', icon: '✅', className: 'status-delivered' };
      case 'RETURNED_TO_STORAGE':
        return { label: 'Returned to Vault', icon: '↩️', className: 'status-returned' };
      default:
        return { label: status || 'Updated', icon: '📋', className: 'status-default' };
    }
  }

  function formatRole(role, name) {
    const actorName = name ? escapeHtml(name) : '';
    switch (role) {
      case 'RECEPTION':
        return `🛎️ <strong>${actorName || 'Reception Staff'}</strong> <span class="role-pill reception">Reception</span>`;
      case 'RESIDENT':
        return `🏠 <strong>${actorName || 'Resident'}</strong> <span class="role-pill resident">Resident</span>`;
      case 'RUNNER':
        return `🏃 <strong>${actorName || 'Delivery Runner'}</strong> <span class="role-pill runner">Runner</span>`;
      case 'ADMIN':
        return `📊 <strong>${actorName || 'Society Admin'}</strong> <span class="role-pill admin">Admin</span>`;
      default:
        return `👤 <strong>${actorName || 'System'}</strong> <span class="role-pill system">${escapeHtml(role || 'User')}</span>`;
    }
  }

  function formatDateTime(isoStr) {
    if (!isoStr) return 'Just now';
    try {
      const d = new Date(isoStr);
      if (isNaN(d.getTime())) return isoStr;
      return d.toLocaleString('en-IN', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
        second: '2-digit',
        hour12: true
      });
    } catch {
      return isoStr;
    }
  }

  function escapeHtml(str) {
    if (!str) return '';
    return String(str)
      .replace(/&/g, '&amp;')
      .replace(/</g, '&lt;')
      .replace(/>/g, '&gt;')
      .replace(/"/g, '&quot;')
      .replace(/'/g, '&#039;');
  }

  // 4. Wire Copy Buttons
  modal.querySelectorAll('.demo-copy-btn').forEach(btn => {
    btn.addEventListener('click', async () => {
      const phone = btn.dataset.phone;
      const pass = btn.dataset.pass;
      const text = `Phone: ${phone}\nPassword: ${pass}`;
      try {
        await navigator.clipboard.writeText(text);
        btn.innerHTML = '<span>✔</span> <span>Copied!</span>';
        setTimeout(() => { btn.innerHTML = '<span>📋</span> <span>Copy Creds</span>'; }, 1800);
      } catch (err) {
        prompt('Copy credentials:', `${phone} | ${pass}`);
      }
    });
  });

  // 4. Wire Instant Role Switch Buttons
  modal.querySelectorAll('.demo-switch-btn').forEach(btn => {
    btn.addEventListener('click', async () => {
      const phone = btn.dataset.phone;
      const pass = btn.dataset.pass;
      const role = btn.dataset.role;

      btn.disabled = true;
      btn.innerHTML = '<span>Authenticating...</span>';

      try {
        const res = await NexDropAPI.auth.login(phone, pass, 1);
        if (res && res.accessToken) {
          closeModal();
          // Navigate to corresponding portal
          if (role === 'RECEPTION') window.location.href = getRelativePath('reception/dashboard.html');
          else if (role === 'RESIDENT') window.location.href = getRelativePath('resident/dashboard.html');
          else if (role === 'RUNNER') window.location.href = getRelativePath('delivery/dashboard.html');
          else if (role === 'ADMIN') window.location.href = getRelativePath('admin/dashboard.html');
        }
      } catch (err) {
        alert(`Login failed: ${err.message}. Please make sure Spring Boot is running on localhost:8080.`);
        btn.disabled = false;
        btn.innerHTML = '<span>Switch Role &rarr;</span>';
      }
    });
  });

  // 5. Wire 3D Sync Buttons
  modal.querySelectorAll('.demo-3d-btn').forEach(btn => {
    btn.addEventListener('click', () => {
      const stageIdx = parseInt(btn.dataset.stage, 10);
      closeModal();
      const container = document.getElementById('heroCanvasContainer') || document.getElementById('threeContainer');
      if (typeof window.nexdropNavigate3DStage === 'function') {
        window.nexdropNavigate3DStage(stageIdx);
        // Scroll to 3D scene smoothly
        container?.scrollIntoView({ behavior: 'smooth', block: 'center' });
      } else {
        // Redirect to landing page with 3D stage hash
        window.location.href = getRelativePath(`index.html#stage-${stageIdx}`);
      }
    });
  });

  // 6. Close Handlers
  function closeModal() {
    modal.classList.remove('open');
  }

  modal.querySelector('#closeDemoGuideBtn')?.addEventListener('click', closeModal);
  modal.querySelector('#dismissDemoGuideBtn')?.addEventListener('click', closeModal);
  modal.addEventListener('click', (e) => {
    if (e.target === modal) closeModal();
  });

  window.addEventListener('keydown', (e) => {
    if (e.key === 'Escape' && modal.classList.contains('open')) closeModal();
  });

  // Helper to open modal
  window.openNexDropDemoGuide = function(targetTab = null) {
    modal.classList.add('open');
    if (targetTab) {
      const btn = modal.querySelector(`.demo-tab-btn[data-tab="${targetTab}"]`);
      if (btn) btn.click();
    }
  };

  // 7. Inject Trigger Pills into Page if not present
  injectTriggerPill();
}

function injectTriggerPill() {
  // If trigger exists, wire it
  const existingTriggers = document.querySelectorAll('.demo-guide-trigger, #openDemoGuideBtn');
  existingTriggers.forEach(t => {
    t.addEventListener('click', (e) => {
      e.preventDefault();
      window.openNexDropDemoGuide();
    });
  });

  // If topbar or header exists and no button present, add floating badge
  if (!document.getElementById('floatingDemoGuideBtn')) {
    const floatingBtn = document.createElement('button');
    floatingBtn.id = 'floatingDemoGuideBtn';
    floatingBtn.className = 'floating-demo-guide-pill';
    floatingBtn.innerHTML = '<span>💡</span> <span>Demo Guide</span>';
    floatingBtn.title = 'Open College Presentation Demo Guide & Role Switcher';
    floatingBtn.addEventListener('click', () => window.openNexDropDemoGuide());
    document.body.appendChild(floatingBtn);
  }
}

function getRelativePath(target) {
  const currentPath = window.location.pathname;
  if (currentPath.includes('/resident/') || currentPath.includes('/reception/') ||
      currentPath.includes('/delivery/') || currentPath.includes('/admin/')) {
    return `../${target}`;
  }
  return target;
}

// Auto-initialize on load
if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', initDemoGuide);
} else {
  initDemoGuide();
}
