/**
 * ============================================================================
 * NEXDROP CORE — MOTION SYSTEM & INTERACTION CONTROLLER
 * Accessible, responsive, and purposeful micro-interactions
 * ============================================================================
 */

/**
 * Opens a modal with smooth spring entrance and keyboard accessibility.
 * @param {string|HTMLElement} modalOrId - Modal overlay element or ID selector
 */
export function openModal(modalOrId) {
  const modal = typeof modalOrId === 'string' 
    ? document.getElementById(modalOrId.replace(/^#/, '')) 
    : modalOrId;

  if (!modal) return;

  // Cancel any closing animation in flight
  modal.classList.remove('is-closing');
  modal.style.display = 'flex';
  
  // Force browser reflow to ensure initial styles are rendered before adding active class
  void modal.offsetWidth;

  modal.classList.add('is-active', 'open');
  modal.setAttribute('aria-hidden', 'false');

  // Prevent background scrolling
  document.body.style.overflow = 'hidden';

  // Bind Escape key listener
  const onKeyDown = (e) => {
    if (e.key === 'Escape') {
      closeModal(modal);
      document.removeEventListener('keydown', onKeyDown);
    }
  };
  modal._escapeListener = onKeyDown;
  document.addEventListener('keydown', onKeyDown);

  // Focus first interactive element or modal itself
  const focusable = modal.querySelector('button, input, select, textarea, [tabindex]:not([tabindex="-1"])');
  if (focusable) {
    setTimeout(() => focusable.focus(), 50);
  }
}

/**
 * Closes a modal with smooth spring exit transition.
 * @param {string|HTMLElement} modalOrId - Modal overlay element or ID selector
 */
export function closeModal(modalOrId) {
  const modal = typeof modalOrId === 'string' 
    ? document.getElementById(modalOrId.replace(/^#/, '')) 
    : modalOrId;

  if (!modal) return;

  modal.classList.remove('is-active', 'open');
  modal.classList.add('is-closing');
  modal.setAttribute('aria-hidden', 'true');

  if (modal._escapeListener) {
    document.removeEventListener('keydown', modal._escapeListener);
    delete modal._escapeListener;
  }

  // Restore body scroll
  document.body.style.overflow = '';

  // Wait for transition duration before hiding display
  setTimeout(() => {
    if (modal.classList.contains('is-closing')) {
      modal.classList.remove('is-closing');
      modal.style.display = 'none';
    }
  }, 240);
}

/**
 * Sets button loading state with spinner and duplicate click prevention.
 * @param {HTMLButtonElement} btn 
 * @param {boolean} isLoading 
 * @param {string} [loadingText]
 */
export function setButtonLoading(btn, isLoading, loadingText = '') {
  if (!btn) return;

  if (isLoading) {
    btn.classList.add('is-loading');
    btn.setAttribute('disabled', 'true');
    btn.setAttribute('aria-busy', 'true');
    if (!btn._originalText) {
      btn._originalText = btn.innerHTML;
    }
    if (loadingText) {
      btn.innerHTML = `<span class="nd-btn-content">${loadingText}</span>`;
    }
  } else {
    btn.classList.remove('is-loading');
    btn.removeAttribute('disabled');
    btn.removeAttribute('aria-busy');
    if (btn._originalText) {
      btn.innerHTML = btn._originalText;
      delete btn._originalText;
    }
  }
}

/**
 * Displays a modernized, accessible toast notification.
 * @param {string} message 
 * @param {'success'|'error'|'warning'|'info'} [type='success']
 * @param {number} [duration=4000]
 */
export function showToast(message, type = 'success', duration = 4000) {
  let toast = document.getElementById('nexdrop-toast');
  if (!toast) {
    toast = document.createElement('div');
    toast.id = 'nexdrop-toast';
    toast.setAttribute('role', 'status');
    toast.setAttribute('aria-live', 'polite');
    document.body.appendChild(toast);
  }

  const iconMap = {
    success: '✓',
    error: '✕',
    warning: '⚠',
    info: 'ℹ'
  };

  const borderColors = {
    success: 'var(--nd-brand-primary, #0B2418)',
    error: 'var(--nd-brand-danger, #DC2626)',
    warning: 'var(--nd-brand-warning, #D97706)',
    info: 'var(--nd-brand-accent, #8CA698)'
  };

  const icon = iconMap[type] || 'ℹ';
  const color = borderColors[type] || borderColors.success;

  toast.innerHTML = `
    <span style="font-weight: 700; font-size: 1.15rem; color: ${color}; flex-shrink: 0;">${icon}</span>
    <span style="flex: 1; line-height: 1.4; padding-right: 8px;">${message}</span>
    <button type="button" aria-label="Close" style="background: none; border: none; font-size: 1rem; color: #888; cursor: pointer; padding: 2px 6px;">&times;</button>
    <div class="toast-progress" style="background: ${color}; animation-duration: ${duration}ms;"></div>
  `;

  toast.style.borderLeftColor = color;
  toast.classList.add('is-visible');

  // Dismiss button click handler
  const closeBtn = toast.querySelector('button');
  if (closeBtn) {
    closeBtn.onclick = () => {
      clearTimeout(toast._timeout);
      toast.classList.remove('is-visible');
    };
  }

  clearTimeout(toast._timeout);
  toast._timeout = setTimeout(() => {
    toast.classList.remove('is-visible');
  }, duration);
}

/**
 * Initializes global accessible interaction bindings.
 */
export function initGlobalMotion() {
  // 1. Auto-bind backdrop click to close for all modal overlays
  document.querySelectorAll('.nd-modal-overlay, .modal-overlay').forEach(overlay => {
    if (!overlay._backdropBound) {
      overlay.addEventListener('click', (e) => {
        if (e.target === overlay) {
          closeModal(overlay);
        }
      });
      overlay._backdropBound = true;
    }
  });

  // 2. Setup mobile sidebar drawer toggle if topbar exists
  const topbar = document.querySelector('.nd-topbar');
  const sidebar = document.querySelector('.nd-sidebar');
  if (topbar && sidebar && !document.getElementById('ndMobileMenuBtn')) {
    const leftSection = topbar.querySelector('.nd-topbar-left');
    if (leftSection) {
      const menuBtn = document.createElement('button');
      menuBtn.id = 'ndMobileMenuBtn';
      menuBtn.setAttribute('aria-label', 'Toggle Navigation Menu');
      menuBtn.style.cssText = 'background:none; border:none; color:var(--nd-color-cream); font-size:1.25rem; cursor:pointer; display:none; padding:4px 8px; margin-right:8px;';
      menuBtn.innerHTML = '☰';

      // Show only on mobile
      const style = document.createElement('style');
      style.textContent = '@media (max-width: 768px) { #ndMobileMenuBtn { display: inline-block !important; } }';
      document.head.appendChild(style);

      // Create backdrop for mobile drawer
      let backdrop = document.querySelector('.nd-sidebar-backdrop');
      if (!backdrop) {
        backdrop = document.createElement('div');
        backdrop.className = 'nd-sidebar-backdrop';
        document.body.appendChild(backdrop);
      }

      menuBtn.addEventListener('click', () => {
        const isOpen = sidebar.classList.toggle('mobile-open');
        backdrop.classList.toggle('active', isOpen);
      });

      backdrop.addEventListener('click', () => {
        sidebar.classList.remove('mobile-open');
        backdrop.classList.remove('active');
      });

      leftSection.prepend(menuBtn);
    }
  }

  // 3. Page entrance animation on main wrapper
  const main = document.querySelector('.nd-main-wrapper, .nd-auth-container, main');
  if (main && !main.classList.contains('nd-fade-in')) {
    main.classList.add('nd-fade-in');
  }
}

// Auto-initialize when DOM is ready
if (typeof document !== 'undefined') {
  if (document.readyState === 'loading') {
    document.addEventListener('DOMContentLoaded', initGlobalMotion);
  } else {
    initGlobalMotion();
  }
}
