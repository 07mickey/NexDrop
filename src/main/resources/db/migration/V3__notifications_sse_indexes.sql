-- ============================================================================
-- V3__notifications_sse_indexes.sql
-- NEXDROP Phase 3B: Optimize Notification Query Performance for SSE & Reconnection
-- ============================================================================

-- Index for Last-Event-ID cursor-based replay recovery
CREATE INDEX idx_notifications_user_cursor ON notifications (society_id, user_id, id);

-- Index for fast unread count calculation and read-all status updates
CREATE INDEX idx_notifications_user_unread ON notifications (society_id, user_id, is_read);
