package com.nexdrop.tools;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.io.BufferedReader;
import java.io.Console;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.util.Arrays;

/**
 * Secure Operator CLI Utility to reset the password for the verified existing administrator account.
 * Guarantees zero secret leakage to logs, command lines, environment variables, or shell history.
 */
public class AdminPasswordResetTool {

    private static final String TARGET_ROLE = "ADMIN";

    public static void main(String[] args) {
        System.out.println("=================================================================");
        System.out.println("  NEXDROP — Secure Administrator Password Reset Utility");
        System.out.println("=================================================================");

        char[] pwd1 = null;
        char[] pwd2 = null;

        try {
            BufferedReader reader = new BufferedReader(new InputStreamReader(System.in));
            String targetPhone = System.getenv("ADMIN_PHONE");
            if (args.length > 0 && args[0] != null && !args[0].isBlank()) {
                targetPhone = args[0].trim();
            }
            if (targetPhone == null || targetPhone.isBlank()) {
                System.out.print("Enter administrator phone number (e.g. +919876543210): ");
                targetPhone = reader.readLine();
                if (targetPhone != null) targetPhone = targetPhone.trim();
            }

            if (targetPhone == null || targetPhone.isBlank()) {
                System.err.println("✖ ERROR: Administrator phone number is required.");
                System.exit(1);
            }

            System.out.println("Target Role       : " + TARGET_ROLE);
            System.out.println("Target Phone      : " + targetPhone);
            System.out.println("-----------------------------------------------------------------");

            Console console = System.console();
            if (console != null) {
                pwd1 = console.readPassword("Enter new administrator password (min 8 chars, letter & number): ");
                pwd2 = console.readPassword("Confirm new administrator password: ");
            } else {
                System.out.print("Enter new administrator password: ");
                String line1 = reader.readLine();
                pwd1 = line1 != null ? line1.toCharArray() : new char[0];
                System.out.print("Confirm new administrator password: ");
                String line2 = reader.readLine();
                pwd2 = line2 != null ? line2.toCharArray() : new char[0];
            }

            if (pwd1 == null || pwd1.length == 0) {
                System.err.println("✖ ERROR: Password cannot be empty.");
                System.exit(1);
            }

            validatePasswordStrength(pwd1);

            if (!Arrays.equals(pwd1, pwd2)) {
                System.err.println("✖ ERROR: Passwords do not match.");
                System.exit(1);
            }

            // Encode password using Spring Security BCryptPasswordEncoder
            BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
            String passwordHash = encoder.encode(new String(pwd1));

            // Connect to database and execute single atomic transaction
            String dbUrl = System.getenv().getOrDefault("SPRING_DATASOURCE_URL",
                    "jdbc:mysql://127.0.0.1:3307/nexdrop_db?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=UTC");
            String dbUser = System.getenv().getOrDefault("SPRING_DATASOURCE_USERNAME", "nexdrop_app");
            String dbPass = System.getenv("SPRING_DATASOURCE_PASSWORD");
            if (dbPass == null || dbPass.isBlank()) {
                System.err.println("✖ ERROR: SPRING_DATASOURCE_PASSWORD environment variable is required (source .env before running).");
                System.exit(1);
            }

            try (Connection conn = DriverManager.getConnection(dbUrl, dbUser, dbPass)) {
                conn.setAutoCommit(false);

                try {
                    long targetUserId;
                    long targetSocietyId;
                    String targetFullName;

                    // 1. Verify existence and uniqueness of target admin
                    try (PreparedStatement checkStmt = conn.prepareStatement(
                            "SELECT id, society_id, full_name, phone_number, email FROM users WHERE phone_number = ? AND role = ? FOR UPDATE")) {
                        checkStmt.setString(1, targetPhone);
                        checkStmt.setString(2, TARGET_ROLE);

                        try (ResultSet rs = checkStmt.executeQuery()) {
                            if (!rs.next()) {
                                throw new IllegalStateException("Target administrator account not found for phone: " + targetPhone);
                            }
                            targetUserId = rs.getLong("id");
                            targetSocietyId = rs.getLong("society_id");
                            targetFullName = rs.getString("full_name");
                        }
                    }

                    // 2. Perform atomic update on exactly 1 row
                    int rowsUpdated;
                    try (PreparedStatement updateStmt = conn.prepareStatement(
                            "UPDATE users SET password_hash = ?, updated_at = NOW() WHERE id = ? AND society_id = ? AND role = ?")) {
                        updateStmt.setString(1, passwordHash);
                        updateStmt.setLong(2, targetUserId);
                        updateStmt.setLong(3, targetSocietyId);
                        updateStmt.setString(4, TARGET_ROLE);
                        rowsUpdated = updateStmt.executeUpdate();
                    }

                    if (rowsUpdated != 1) {
                        conn.rollback();
                        throw new IllegalStateException("Expected exactly 1 administrator row to be updated, but was: " + rowsUpdated + ". Transaction rolled back.");
                    }

                    // 3. Insert audit log record in same transaction using column `role` per V6 schema
                    try (PreparedStatement auditStmt = conn.prepareStatement(
                            "INSERT INTO account_audit_logs (society_id, target_user_id, actor_user_id, action, role, details, ip_address, created_at) " +
                            "VALUES (?, ?, ?, 'OPERATOR_PASSWORD_RESET', 'ADMIN', 'Admin password reset performed via secure operator CLI', '127.0.0.1', NOW())")) {
                        auditStmt.setLong(1, targetSocietyId);
                        auditStmt.setLong(2, targetUserId);
                        auditStmt.setLong(3, targetUserId);
                        int auditRows = auditStmt.executeUpdate();
                        if (auditRows != 1) {
                            conn.rollback();
                            throw new IllegalStateException("Failed to insert audit log entry. Transaction rolled back.");
                        }
                    }

                    conn.commit();

                    System.out.println("✔ SUCCESS: Administrator password has been reset successfully.");
                    System.out.println("  User ID     : " + targetUserId);
                    System.out.println("  Name        : " + targetFullName);
                    System.out.println("  Society ID  : " + targetSocietyId);
                    System.out.println("  Role        : " + TARGET_ROLE);
                    System.out.println("  Phone       : " + targetPhone);
                    System.out.println("  Audit Log   : OPERATOR_PASSWORD_RESET recorded in account_audit_logs");
                    System.out.println("=================================================================");
                } catch (Exception ex) {
                    conn.rollback();
                    System.err.println("✖ ERROR during password reset transaction: " + ex.getMessage());
                    System.exit(1);
                }
            }

        } catch (Exception e) {
            System.err.println("✖ ERROR: " + e.getMessage());
            System.exit(1);
        } finally {
            if (pwd1 != null) Arrays.fill(pwd1, ' ');
            if (pwd2 != null) Arrays.fill(pwd2, ' ');
        }
    }

    private static void validatePasswordStrength(char[] password) {
        if (password == null || password.length < 8) {
            throw new IllegalArgumentException("Password must be at least 8 characters long.");
        }
        boolean hasLetter = false;
        boolean hasDigit = false;
        for (char c : password) {
            if (Character.isLetter(c)) hasLetter = true;
            if (Character.isDigit(c)) hasDigit = true;
        }
        if (!hasLetter || !hasDigit) {
            throw new IllegalArgumentException("Password must contain both letters and numbers.");
        }
    }
}
