/**
 * ============================================================================
 * NEXDROP CORE — TOAST NOTIFICATIONS & ALERTS
 * Accessible, animated, with semantic colors and countdown progress bar
 * ============================================================================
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

  const borderColorMap = {
    success: 'var(--nd-brand-primary, #0B2418)',
    error: 'var(--nd-brand-danger, #DC2626)',
    warning: 'var(--nd-brand-warning, #D97706)',
    info: 'var(--nd-brand-accent, #8CA698)'
  };

  const icon = iconMap[type] || 'ℹ';
  const borderColor = borderColorMap[type] || borderColorMap.success;

  toast.innerHTML = `
    <span style="font-weight: 700; font-size: 1.15rem; color: ${borderColor}; flex-shrink: 0;">${icon}</span>
    <span style="flex: 1; line-height: 1.4; padding-right: 8px;">${message}</span>
    <button type="button" aria-label="Close" style="background: none; border: none; font-size: 1.1rem; color: #888; cursor: pointer; padding: 0 4px; line-height: 1;">&times;</button>
    <div class="toast-progress" style="background: ${borderColor}; animation-duration: ${duration}ms;"></div>
  `;

  toast.style.borderLeftColor = borderColor;
  toast.classList.add('is-visible');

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
