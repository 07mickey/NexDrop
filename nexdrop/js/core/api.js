/**
 * ============================================================================
 * NEXDROP CORE — CENTRALIZED API CLIENT
 * Connects directly to Spring Boot REST endpoints at /api/v1
 * Handles Bearer JWT injection, ProblemDetail (RFC 7807) error parsing, and 401 handling.
 * ============================================================================
 */

// Automatically resolve API URL: if on dev proxy (e.g. port 5555) or remote host, use same-origin proxy
export const API_CONFIG = {
  BASE_URL: (typeof window !== 'undefined' && window.location.port !== '8080')
    ? `${window.location.origin}/api/v1`
    : 'http://localhost:8080/api/v1',
  DEFAULT_SOCIETY_ID: 1,
};

export const STORAGE_KEYS = {
  TOKEN: 'nexdrop_access_token',
  USER: 'nexdrop_user_profile',
};

/**
 * Universal fetch wrapper for NexDrop API
 */
export async function apiRequest(endpoint, options = {}) {
  const url = `${API_CONFIG.BASE_URL}${endpoint}`;
  const token = sessionStorage.getItem(STORAGE_KEYS.TOKEN) || localStorage.getItem(STORAGE_KEYS.TOKEN);

  const headers = {
    'Content-Type': 'application/json',
    'Accept': 'application/json',
    ...(token ? { 'Authorization': `Bearer ${token}` } : {}),
    ...(options.headers || {}),
  };

  const config = {
    ...options,
    headers,
  };

  try {
    const response = await fetch(url, config);

    // 401 Unauthorized: Session expired or invalid credentials
    if (response.status === 401) {
      console.warn('Session expired or unauthorized request to:', endpoint);
      const isLoginOrLanding = window.location.pathname.endsWith('login.html') ||
                               window.location.pathname.endsWith('index.html') ||
                               window.location.pathname === '/' ||
                               window.location.pathname === '/nexdrop/';
      if (!isLoginOrLanding) {
        localStorage.removeItem(STORAGE_KEYS.TOKEN);
        localStorage.removeItem(STORAGE_KEYS.USER);
        sessionStorage.removeItem(STORAGE_KEYS.TOKEN);
        sessionStorage.removeItem(STORAGE_KEYS.USER);
        const base = window.location.pathname.includes('/nexdrop/') ? '/nexdrop/' : '/';
        window.location.href = `${base}login.html?session_expired=true`;
      }
      const errData = await response.json().catch(() => ({ message: 'Authentication required' }));
      throw new Error(errData.detail || errData.message || 'Authentication required');
    }

    // 403 Forbidden: Access Denied
    if (response.status === 403) {
      const errData = await response.json().catch(() => ({ message: 'Access denied: Insufficient permissions' }));
      throw new Error(errData.detail || errData.message || 'Access denied');
    }

    // Handle 204 No Content
    if (response.status === 204) {
      return null;
    }

    // Other HTTP Error responses (RFC 7807 ProblemDetail or Spring Boot default error)
    if (!response.ok) {
      const errData = await response.json().catch(() => null);
      let errorMsg = `Request failed (HTTP ${response.status})`;
      if (errData) {
        if (errData.detail) {
          errorMsg = errData.detail;
        } else if (errData.validationErrors && Array.isArray(errData.validationErrors)) {
          errorMsg = errData.validationErrors.join(', ');
        } else if (errData.message) {
          errorMsg = errData.message;
        } else if (errData.error) {
          errorMsg = errData.error;
        }
      }
      throw new Error(errorMsg);
    }

    return await response.json();
  } catch (error) {
    if (error.name === 'TypeError' && error.message.includes('fetch')) {
      console.error(`Network error connecting to backend: ${url}`);
      throw new Error('Unable to reach backend server at http://localhost:8080. Please ensure Spring Boot is running.');
    }
    throw error;
  }
}

/**
 * NexDrop Domain API Client
 */
export const NexDropAPI = {
  // Authentication & Profile
  auth: {
    async login(arg1, arg2, arg3) {
      let phoneNumber, password, societyId;
      if (typeof arg1 === 'object' && arg1 !== null) {
        phoneNumber = arg1.phoneNumber || arg1.phone;
        password = arg1.password;
        societyId = arg1.societyId || null;
      } else {
        phoneNumber = arg1;
        password = arg2;
        societyId = arg3 || null;
      }
      const payload = { phoneNumber, password };
      if (societyId) {
        payload.societyId = Number(societyId);
      }
      const response = await apiRequest('/auth/login', {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      if (response && response.accessToken) {
        sessionStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        sessionStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        localStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        localStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        // Provide convenient aliases
        response.token = response.accessToken;
        response.role = response.user?.role;
      }
      return response;
    },

    async loginRole(role, identifier, password, societyId = null) {
      const endpoint = `/auth/${role.toLowerCase()}/login`;
      const payload = { phoneNumber: identifier, loginId: identifier, password };
      if (societyId) payload.societyId = Number(societyId);

      const response = await apiRequest(endpoint, {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      if (response && response.accessToken) {
        sessionStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        sessionStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        localStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        localStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        response.token = response.accessToken;
        response.role = response.user?.role;
      }
      return response;
    },

    async residentLogin(phoneNumber, password, societyId) {
      return this.loginRole('RESIDENT', phoneNumber, password, societyId);
    },

    async receptionLogin(identifier, password, societyId) {
      return this.loginRole('RECEPTION', identifier, password, societyId);
    },

    async runnerLogin(identifier, password, societyId) {
      return this.loginRole('RUNNER', identifier, password, societyId);
    },

    async adminLogin(phoneNumber, password, societyId) {
      return this.loginRole('ADMIN', phoneNumber, password, societyId);
    },

    async platformLogin(identifier, password) {
      const payload = { phoneNumber: identifier, loginId: identifier, password };
      const response = await apiRequest('/auth/platform/login', {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      if (response && response.accessToken) {
        sessionStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        sessionStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        localStorage.setItem(STORAGE_KEYS.TOKEN, response.accessToken);
        localStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(response.user));
        response.token = response.accessToken;
        response.role = response.user?.role;
      }
      return response;
    },

    async requestAdminPasswordReset(staffLoginId, requestNote = '') {
      return await apiRequest('/public/admin-password-requests', {
        method: 'POST',
        body: JSON.stringify({ staffLoginId, requestNote })
      });
    },

    async bootstrapPlatformSuperAdmin(payload, secret = null) {
      const headers = secret ? { 'X-Platform-Bootstrap-Secret': secret } : {};
      return await apiRequest('/auth/bootstrap/platform-super-admin', {
        method: 'POST',
        headers,
        body: JSON.stringify(payload)
      });
    },

    async registerResident(payload) {
      return await apiRequest('/auth/register', {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },

    async bootstrapAdmin(payload, secret = null) {
      const headers = secret ? { 'X-Bootstrap-Secret': secret } : {};
      return await apiRequest('/auth/bootstrap/admin', {
        method: 'POST',
        headers,
        body: JSON.stringify(payload)
      });
    },

    async getInvitationDetails(token) {
      return await apiRequest('/auth/invitation-details', {
        method: 'POST',
        body: JSON.stringify({ token: token ? token.trim() : '' })
      });
    },

    async activateAccount(token, password, staffLoginId = null) {
      const payload = { token, password };
      if (staffLoginId) payload.staffLoginId = staffLoginId;
      return await apiRequest('/auth/activate-account', {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },

    async changeStaffPassword(currentPassword, newPassword) {
      return await apiRequest('/auth/staff/change-password', {
        method: 'POST',
        body: JSON.stringify({ currentPassword, newPassword })
      });
    },

    async resetStaffPasswordWithCode(staffLoginId, resetCode, newPassword) {
      return await apiRequest('/auth/staff/reset-password', {
        method: 'POST',
        body: JSON.stringify({ staffLoginId, resetCode, newPassword })
      });
    },

    async getProfile() {
      const user = await apiRequest('/auth/me');
      if (user) {
        sessionStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(user));
        localStorage.setItem(STORAGE_KEYS.USER, JSON.stringify(user));
      }
      return user;
    },

    logout() {
      sessionStorage.removeItem(STORAGE_KEYS.TOKEN);
      sessionStorage.removeItem(STORAGE_KEYS.USER);
      localStorage.removeItem(STORAGE_KEYS.TOKEN);
      localStorage.removeItem(STORAGE_KEYS.USER);
      const base = window.location.pathname.includes('/nexdrop/') ? '/nexdrop/' : '/';
      window.location.href = `${base}login.html`;
    },

    getCurrentUser() {
      try {
        const stored = sessionStorage.getItem(STORAGE_KEYS.USER) || localStorage.getItem(STORAGE_KEYS.USER);
        return stored ? JSON.parse(stored) : null;
      } catch (e) {
        return null;
      }
    },

    isAuthenticated() {
      const token = sessionStorage.getItem(STORAGE_KEYS.TOKEN) || localStorage.getItem(STORAGE_KEYS.TOKEN);
      return !!token;
    }
  },

  // Society Directory
  directory: {
    async listResidents(societyId, query = null) {
      let q = `/society/residents?societyId=${societyId}`;
      if (query) q += `&query=${encodeURIComponent(query)}`;
      return await apiRequest(q);
    },

    async listUnits(societyId) {
      return await apiRequest(`/society/units?societyId=${societyId}`);
    }
  },

  // Parcel Operations
  parcels: {
    async listResidentParcels(societyId, residentId, status = null) {
      let q = `/parcels/resident?societyId=${societyId}&residentId=${residentId}`;
      if (status) q += `&status=${status}`;
      return await apiRequest(q);
    },

    async listSocietyParcels(societyId, staffId, status = null, unitId = null, tracking = null) {
      let q = `/parcels/society?societyId=${societyId}&staffId=${staffId}`;
      if (status) q += `&status=${status}`;
      if (unitId) q += `&unitId=${unitId}`;
      if (tracking) q += `&trackingNumber=${encodeURIComponent(tracking)}`;
      return await apiRequest(q);
    },

    async getParcelDetails(parcelId, societyId = 1) {
      return await apiRequest(`/parcels/${parcelId}?societyId=${societyId}`);
    },

    async getById(parcelId, societyId = null) {
      const user = NexDropAPI.auth.getCurrentUser();
      const sId = societyId || user?.societyId || 1;
      return await this.getParcelDetails(parcelId, sId);
    },

    async getAll(societyId = null) {
      const user = NexDropAPI.auth.getCurrentUser();
      const sId = societyId || user?.societyId || 1;
      if (user && user.role === 'RESIDENT') {
        return await this.listResidentParcels(sId, user.id);
      }
      const staffId = user?.userId || user?.id || 1;
      return await this.listSocietyParcels(sId, staffId);
    },

    async receive(parcelId, payload = {}) {
      return await this.recordReceptionIntake(parcelId, {
        holdingLocation: payload.shelfLocation || payload.holdingLocation || 'RACK-B2',
        ...payload
      });
    },

    async getParcelHistory(parcelId, societyId = 1) {
      return await apiRequest(`/parcels/${parcelId}/history?societyId=${societyId}`);
    },

    async getHistory(parcelId, societyId = 1) {
      return await this.getParcelHistory(parcelId, societyId);
    },

    async preRegisterExpectedParcel(payload) {
      return await apiRequest('/parcels/expected', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },

    async requestParcel(payload) {
      return await apiRequest('/parcels/request', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },

    async registerReceivedParcel(payload) {
      return await apiRequest('/parcels/intake', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },

    async recordReceptionIntake(parcelId, payload) {
      return await apiRequest(`/parcels/${parcelId}/intake`, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    }
  },

  // Resident-Controlled One-Time Delivery OTP Authorization
  otpAuthorization: {
    async requestAccess(parcelId, notes = null) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/request`, {
        method: 'POST',
        body: JSON.stringify({ notes }),
      });
    },

    async approve(parcelId, authId, notes = null) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/${authId}/approve`, {
        method: 'PATCH',
        body: JSON.stringify({ notes }),
      });
    },

    async deny(parcelId, authId, notes = null) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/${authId}/deny`, {
        method: 'PATCH',
        body: JSON.stringify({ notes }),
      });
    },

    async revoke(parcelId, authId) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/${authId}/revoke`, {
        method: 'PATCH',
      });
    },

    async reveal(parcelId, authId) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/${authId}/reveal`, {
        method: 'POST',
      });
    },

    async revealInitial(parcelId) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations/initial-reveal`, {
        method: 'POST',
      });
    },

    async listForParcel(parcelId) {
      return await apiRequest(`/parcels/${parcelId}/otp-authorizations`);
    },

    async listMyAuthorizations() {
      return await apiRequest('/residents/me/otp-authorizations');
    }
  },

  // Shopping Delivery OTP Delegation (Commercial Couriers: Amazon, Flipkart, Myntra, etc.)
  delegation: {
    async delegateCourierOtp(parcelId, payload, societyId = 1) {
      return await apiRequest(`/parcels/${parcelId}/delegate-courier-otp?societyId=${societyId}`, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },

    async getCourierOtpStatus(parcelId, societyId = 1) {
      return await apiRequest(`/parcels/${parcelId}/courier-otp-status?societyId=${societyId}`);
    },

    async recoverCourierOtp(parcelId, societyId = 1, idempotencyKey = null) {
      const headers = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {};
      return await apiRequest(`/parcels/${parcelId}/recover-courier-otp?societyId=${societyId}`, {
        method: 'POST',
        headers,
      });
    },

    async recover(parcelId, societyId = 1) {
      return await this.recoverCourierOtp(parcelId, societyId);
    }
  },

  // Delivery Booking & Slots
  bookings: {
    async listResidentBookings(societyId, residentId) {
      return await apiRequest(`/delivery-bookings/resident?societyId=${societyId}&residentId=${residentId}`);
    },

    async listEligibleParcels(societyId, residentId) {
      return await apiRequest(`/delivery-bookings/eligible-parcels?societyId=${societyId}&residentId=${residentId}`);
    },

    async listAvailableSlots(societyId, date = null) {
      let q = `/delivery-slots/available?societyId=${societyId}`;
      if (date) q += `&date=${date}`;
      return await apiRequest(q);
    },

    async createBooking(payload, idempotencyKey = null) {
      const headers = idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : {};
      return await apiRequest('/delivery-bookings', {
        method: 'POST',
        headers,
        body: JSON.stringify(payload),
      });
    },

    async getBookingDetails(bookingId, societyId) {
      return await apiRequest(`/delivery-bookings/${bookingId}?societyId=${societyId}`);
    },

    async getHandoverOtp(bookingId, societyId, residentId = null) {
      let q = `/delivery-bookings/${bookingId}/handover-otp?societyId=${societyId}`;
      if (residentId) q += `&residentId=${residentId}`;
      return await apiRequest(q);
    },

    async regenerateHandoverOtp(bookingId, payload) {
      return await apiRequest(`/delivery-bookings/${bookingId}/handover-otp/regenerate`, {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    }
  },

  // Reception Dispatch & Runner Allocation
  assignments: {
    async listUnassignedBookings(societyId, staffId) {
      return await apiRequest(`/delivery-assignments/unassigned?societyId=${societyId}&staffId=${staffId}`);
    },

    async listEligibleRunners(societyId, staffId) {
      return await apiRequest(`/delivery-assignments/eligible-runners?societyId=${societyId}&staffId=${staffId}`);
    },

    async assignRunner(payload, runnerId) {
      let body = payload;
      if (typeof payload === 'number') {
        const user = NexDropAPI.auth.getCurrentUser();
        body = {
          bookingId: payload,
          runnerId: runnerId || 3,
          societyId: user?.societyId || 1,
          staffId: user?.userId || user?.id || 488
        };
      }
      return await apiRequest('/delivery-assignments', {
        method: 'POST',
        body: JSON.stringify(body),
      });
    },

    async getAssignmentDetails(assignmentId, societyId) {
      return await apiRequest(`/delivery-assignments/${assignmentId}?societyId=${societyId}`);
    }
  },

  // Runner Doorstep Execution
  runner: {
    async listAssignedDeliveries(societyId, runnerId) {
      let q = '/runner/deliveries';
      if (societyId && runnerId) q += `?societyId=${societyId}&runnerId=${runnerId}`;
      return await apiRequest(q);
    },

    async getDeliveryDetails(assignmentId, societyId, runnerId) {
      let q = `/runner/deliveries/${assignmentId}`;
      if (societyId && runnerId) q += `?societyId=${societyId}&runnerId=${runnerId}`;
      return await apiRequest(q);
    },

    async confirmPickup(assignmentId) {
      return await apiRequest(`/runner/deliveries/${assignmentId}/pickup`, {
        method: 'POST'
      });
    },

    async getHistory() {
      return await apiRequest('/runner/deliveries/history');
    },

    async verifyOtpAndDeliver(payload) {
      return await apiRequest('/delivery-attempts/verify-otp', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    },

    async recordFailure(payload) {
      return await apiRequest('/delivery-attempts/record-failure', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
    }
  },

  // Society Administration & Monitoring
  admin: {
    async getStats(societyId) {
      let q = '/admin/dashboard/stats';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async listParcels(societyId) {
      let q = '/admin/parcels';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async listStaff(societyId) {
      let q = '/admin/staff';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async createStaff(payload) {
      return await apiRequest('/admin/staff', {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },

    async inviteStaff(payload, societyId = null) {
      let q = '/admin/staff/invite';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q, {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    },

    async listInvitations(societyId = null) {
      let q = '/admin/staff/invitations';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async revokeInvitation(invitationId, societyId = null) {
      let q = `/admin/staff/invitations/${invitationId}`;
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q, {
        method: 'DELETE'
      });
    },

    async listStaffActivity(societyId = null) {
      let q = '/admin/staff/activity';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async updateStaffStatus(userId, active) {
      return await apiRequest(`/admin/staff/${userId}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ active })
      });
    },

    async toggleStaffStatus(userId) {
      return await apiRequest(`/admin/staff/${userId}/toggle-status`, {
        method: 'PATCH'
      });
    },

    async verifyResidentUnit(residentId, verified) {
      return await apiRequest(`/admin/residents/${residentId}/verify-unit`, {
        method: 'PATCH',
        body: JSON.stringify({ verified })
      });
    },

    async resetStaffPassword(userId, societyId = null) {
      let q = `/admin/staff/${userId}/reset-password`;
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q, {
        method: 'POST'
      });
    },

    async getStaffDetails(userId, societyId = null) {
      let q = `/admin/staff/${userId}`;
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async listResidents(societyId = null) {
      let q = '/admin/residents';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    async listRunnerAssignments(societyId = null) {
      let q = '/admin/runner-assignments';
      if (societyId) q += `?societyId=${societyId}`;
      return await apiRequest(q);
    },

    support: {
      async createIssue(payload) {
        return await apiRequest('/admin/support-issues', {
          method: 'POST',
          body: JSON.stringify(payload)
        });
      },

      async listIssues() {
        return await apiRequest('/admin/support-issues');
      },

      async getIssue(id) {
        return await apiRequest(`/admin/support-issues/${id}`);
      },

      async addMessage(id, payload) {
        return await apiRequest(`/admin/support-issues/${id}/messages`, {
          method: 'POST',
          body: JSON.stringify(payload)
        });
      },

      async reopenIssue(id) {
        return await apiRequest(`/admin/support-issues/${id}/reopen`, {
          method: 'POST'
        });
      }
    }
  },

  // System Health
  system: {
    async checkHealth() {
      return await apiRequest('/health');
    }
  },

  // Special Handling Requests (Phase 3A)
  specialRequests: {
    async create(data) {
      return await apiRequest('/special-requests', {
        method: 'POST',
        body: JSON.stringify(data),
      });
    },

    async listMyRequests() {
      return await apiRequest('/special-requests/my');
    },

    async getDetails(id) {
      return await apiRequest(`/special-requests/${id}`);
    },

    async cancel(id, reason) {
      let q = `/special-requests/${id}/cancel`;
      if (reason) q += `?reason=${encodeURIComponent(reason)}`;
      return await apiRequest(q, {
        method: 'PATCH',
      });
    },

    async listReceptionInbox(status = null) {
      let q = '/special-requests';
      if (status && status !== 'ALL') q += `?status=${encodeURIComponent(status)}`;
      return await apiRequest(q);
    },

    async updateStatus(id, payload) {
      return await apiRequest(`/special-requests/${id}/status`, {
        method: 'PATCH',
        body: JSON.stringify(payload),
      });
    },

    async getHistory(id) {
      return await apiRequest(`/special-requests/${id}/history`);
    }
  },

  // In-App Notifications
  notifications: {
    async list() {
      return await apiRequest('/notifications');
    },

    async getUnreadCount() {
      return await apiRequest('/notifications/unread-count');
    },

    async markAsRead(id) {
      return await apiRequest(`/notifications/${id}/read`, {
        method: 'PATCH',
      });
    },

    async markAllAsRead() {
      return await apiRequest('/notifications/read-all', {
        method: 'PATCH',
      });
    },

    async getStreamTicket() {
      return await apiRequest('/notifications/stream/ticket', {
        method: 'POST',
      });
    }
  },

  // Public Onboarding
  public: {
    async registerSociety(payload) {
      return await apiRequest('/public/society-registrations', {
        method: 'POST',
        body: JSON.stringify(payload)
      });
    }
  },

  // Platform Super Admin
  platform: {
    async getStats() {
      return await apiRequest('/platform/stats');
    },

    async listApplications(status = null) {
      let q = '/platform/society-requests';
      if (status && status !== 'ALL') q += `?status=${encodeURIComponent(status)}`;
      return await apiRequest(q);
    },

    async getApplicationDetails(id) {
      return await apiRequest(`/platform/society-requests/${id}`);
    },

    async approveApplication(id) {
      return await apiRequest(`/platform/society-requests/${id}/approve`, {
        method: 'POST'
      });
    },

    async rejectApplication(id, reason) {
      return await apiRequest(`/platform/society-requests/${id}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason })
      });
    },

    async listSocieties(status = null) {
      let q = '/platform/societies';
      if (status && status !== 'ALL') q += `?status=${encodeURIComponent(status)}`;
      return await apiRequest(q);
    },

    async approveSociety(id) {
      return await apiRequest(`/platform/societies/${id}/approve`, {
        method: 'POST'
      });
    },

    async rejectSociety(id, reason) {
      return await apiRequest(`/platform/societies/${id}/reject`, {
        method: 'POST',
        body: JSON.stringify({ reason })
      });
    },

    async getSocietyDetails(id) {
      return await apiRequest(`/platform/societies/${id}`);
    },

    async getSociety(id) {
      return await this.getSocietyDetails(id);
    },

    async suspendSociety(id, reason) {
      return await apiRequest(`/platform/societies/${id}/suspend`, {
        method: 'POST',
        body: JSON.stringify({ reason })
      });
    },

    async reactivateSociety(id) {
      return await apiRequest(`/platform/societies/${id}/reactivate`, {
        method: 'POST'
      });
    },

    async listAuditLogs() {
      return await apiRequest('/platform/audit-logs');
    },

    async getSocietyUsers(societyId) {
      return await apiRequest(`/platform/societies/${societyId}/users`);
    },

    async updateSocietyUserStatus(societyId, userId, active) {
      return await apiRequest(`/platform/societies/${societyId}/users/${userId}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ active })
      });
    },

    async resetSocietyAdminPassword(societyId) {
      return await apiRequest(`/platform/societies/${societyId}/admin/reset-password`, {
        method: 'POST'
      });
    },

    async listAdminPasswordRequests(status = null) {
      const query = status ? `?status=${encodeURIComponent(status)}` : '';
      return await apiRequest(`/platform/admin-password-requests${query}`);
    },

    async issueAdminPasswordRequestReset(requestId) {
      return await apiRequest(`/platform/admin-password-requests/${requestId}/issue-reset`, { method: 'POST' });
    },

    async rejectAdminPasswordRequest(requestId, reason) {
      return await apiRequest(`/platform/admin-password-requests/${requestId}/reject`, {
        method: 'POST', body: JSON.stringify({ reason })
      });
    },

    async getSocietyUsage(societyId) {
      return await apiRequest(`/platform/societies/${societyId}/usage`);
    },

    support: {
      async listIssues(filters = {}) {
        let q = '/platform/support-issues';
        const params = new URLSearchParams();
        if (filters.societyId) params.append('societyId', filters.societyId);
        if (filters.status) params.append('status', filters.status);
        if (filters.priority) params.append('priority', filters.priority);
        const qs = params.toString();
        if (qs) q += `?${qs}`;
        return await apiRequest(q);
      },

      async getIssue(id) {
        return await apiRequest(`/platform/support-issues/${id}`);
      },

      async addMessage(id, payload) {
        return await apiRequest(`/platform/support-issues/${id}/messages`, {
          method: 'POST',
          body: JSON.stringify(payload)
        });
      },

      async updateStatus(id, status) {
        return await apiRequest(`/platform/support-issues/${id}/status`, {
          method: 'PATCH',
          body: JSON.stringify({ status })
        });
      },

      async resolveIssue(id, resolutionNotes) {
        return await apiRequest(`/platform/support-issues/${id}/resolve`, {
          method: 'POST',
          body: JSON.stringify({ resolutionNotes })
        });
      },

      async reopenIssue(id) {
        return await apiRequest(`/platform/support-issues/${id}/reopen`, {
          method: 'POST'
        });
      }
    }
  }
};

// Backwards-compatible convenience aliases
NexDropAPI.delegations = NexDropAPI.delegation;
NexDropAPI.deliveries = NexDropAPI.assignments;

if (typeof window !== 'undefined') {
  window.NexDropAPI = NexDropAPI;
}
