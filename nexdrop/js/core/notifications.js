/**
 * ============================================================================
 * NEXDROP CORE — TOAST NOTIFICATIONS & ALERTS (21st.dev REFINED)
 * Includes semantic border, timer progress bar, and animated entrance
 * ============================================================================
 */

export function showToast(message, type = 'success') {
  let toast = document.getElementById('nexdrop-toast');
  if (!toast) {
    toast = document.createElement('div');
    toast.id = 'nexdrop-toast';
    document.body.appendChild(toast);
  }

  const iconMap = {
    success: '✓',
    error: '✕',
    warning: '⚠',
    info: 'ℹ'
  };

  const borderColorMap = {
    success: 'var(--nd-brand-secondary)',
    error: 'var(--nd-brand-danger)',
    warning: 'var(--nd-brand-warning)',
    info: 'var(--nd-brand-accent)'
  };

  const icon = iconMap[type] || 'ℹ';
  const borderColor = borderColorMap[type] || 'var(--nd-brand-secondary)';

  toast.innerHTML = `
    <span style="font-weight: 700; font-size: 1.1rem; color: ${borderColor}; flex-shrink: 0;">${icon}</span>
    <span style="flex: 1; line-height: 1.35; padding-right: 0.5rem;">${message}</span>
    <div class="toast-progress" style="background: ${borderColor};"></div>
  `;
  toast.style.borderLeftColor = borderColor;
  toast.style.opacity = '1';
  toast.style.transform = 'translateY(0)';

  clearTimeout(toast._timeout);
  toast._timeout = setTimeout(() => {
    toast.style.opacity = '0';
    toast.style.transform = 'translateY(16px)';
  }, 4000);
}
