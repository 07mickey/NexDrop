-- Society Admin password assistance requests reviewed by a Platform Owner.
CREATE TABLE admin_password_requests (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    request_note VARCHAR(500) NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at DATETIME NULL,
    reviewed_by_user_id BIGINT NULL,
    rejection_reason VARCHAR(500) NULL,
    CONSTRAINT fk_admin_password_request_user FOREIGN KEY (user_id) REFERENCES users(id),
    CONSTRAINT fk_admin_password_request_reviewer FOREIGN KEY (reviewed_by_user_id) REFERENCES users(id),
    INDEX idx_admin_password_request_status_created (status, created_at),
    INDEX idx_admin_password_request_user_status (user_id, status)
);
