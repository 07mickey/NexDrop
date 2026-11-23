/**
 * ============================================================================
 * NEXDROP CORE — AUTHENTICATION & ACCESS CONTROL
 * Manages user sessions, role-based route protection, and demo credentials.
 * ============================================================================
 */

import { NexDropAPI } from './api.js';

export const BACKEND_DEMO_CREDENTIALS = {
  RECEPTION: {
    phone: '+919100000001',
    password: 'StaffPass123!',
    role: 'RECEPTION',
    label: 'Reception Desk (Anita Sharma)',
    target: 'reception/dashboard.html'
  },
  RESIDENT: {
    phone: '+919200000002',
    password: 'ResidentPass123!',
    role: 'RESIDENT',
    label: 'Resident (Vikram Sen - Flat 304)',
    target: 'resident/dashboard.html'
  },
  RUNNER: {
    phone: '+919300000003',
    password: 'RunnerPass123!',
    role: 'RUNNER',
    label: 'Doorstep Runner (Ramesh Kumar)',
    target: 'delivery/dashboard.html'
  },
  ADMIN: {
    phone: '+919400000004',
    password: 'AdminPass123!',
    role: 'ADMIN',
    label: 'Society Manager (Priya Nair)',
    target: 'admin/dashboard.html'
  }
};

export function getBasePath() {
  const p = window.location.pathname;
  if (p.includes('/nexdrop/')) {
    return '/nexdrop/';
  }
  return '/';
}

export function navigateToRolePortal(role) {
  const base = getBasePath();
  switch (role) {
    case 'RESIDENT':
      window.location.href = `${base}resident/dashboard.html`;
      break;
    case 'RECEPTION':
      window.location.href = `${base}reception/dashboard.html`;
      break;
    case 'RUNNER':
      window.location.href = `${base}delivery/dashboard.html`;
      break;
    case 'ADMIN':
      window.location.href = `${base}admin/dashboard.html`;
      break;
    default:
      window.location.href = `${base}resident/dashboard.html`;
  }
}

/**
 * Enforce role-based route protection on protected pages
 */
export function enforceRoleAccess(allowedRoles = []) {
  if (!NexDropAPI.auth.isAuthenticated()) {
    const base = getBasePath();
    window.location.href = `${base}login.html?session_expired=true`;
    return false;
  }

  const user = NexDropAPI.auth.getCurrentUser();
  if (!user) {
    const base = getBasePath();
    window.location.href = `${base}login.html?session_expired=true`;
    return false;
  }

  if (allowedRoles.length > 0 && !allowedRoles.includes(user.role)) {
    console.warn(`User role ${user.role} is not permitted for this page. Allowed:`, allowedRoles);
    const base = getBasePath();
    window.location.href = `${base}unauthorized.html`;
    return false;
  }

  return true;
}

/**
 * Populate UI with current user profile in sidebar & topbar
 */
export function syncUserProfileUI() {
  const user = NexDropAPI.auth.getCurrentUser();
  if (!user) return;

  // Sidebar User Name
  const nameEls = document.querySelectorAll('.user-name, #sidebarUserName');
  nameEls.forEach(el => { el.innerText = user.fullName || 'User'; });

  // Sidebar Role Label
  const roleEls = document.querySelectorAll('.user-role-label, #sidebarUserRole');
  roleEls.forEach(el => {
    let roleText = user.role;
    if (user.role === 'RESIDENT') roleText = `Resident • Flat ${user.unitNumber || '304'}`;
    if (user.role === 'RECEPTION') roleText = 'Front Desk Staff';
    if (user.role === 'RUNNER') roleText = 'Doorstep Runner';
    if (user.role === 'ADMIN') roleText = 'Society Administrator';
    el.innerText = roleText;
  });

  // Avatar Initials
  const avatarEls = document.querySelectorAll('.user-avatar-badge, #sidebarUserAvatar');
  avatarEls.forEach(el => {
    if (user.fullName) {
      const parts = user.fullName.split(' ');
      el.innerText = parts.length > 1 ? `${parts[0][0]}${parts[1][0]}` : user.fullName.substring(0, 2);
    }
  });

  // Topbar Greeting
  const greetingEl = document.getElementById('userGreeting');
  if (greetingEl && user.fullName) {
    greetingEl.innerText = user.fullName.split(' ')[0];
  }
}

export function getCurrentUser() {
  return NexDropAPI.auth.getCurrentUser();
}

export function logout() {
  NexDropAPI.auth.logout();
}
