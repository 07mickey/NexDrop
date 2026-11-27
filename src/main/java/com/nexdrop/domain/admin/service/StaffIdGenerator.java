package com.nexdrop.domain.admin.service;

import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.UserRepository;
import org.springframework.stereotype.Component;

import java.security.SecureRandom;

/**
 * Generates unique, permanent, collision-resistant Staff Login IDs for RECEPTION and RUNNER accounts.
 * Format examples: REC-7K42, RUN-9P31.
 */
@Component
public class StaffIdGenerator {

    private static final String CHARSET = "23456789ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final int CODE_LENGTH = 4;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository userRepository;

    public StaffIdGenerator(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    /**
     * Generates a unique Staff Login ID for the given staff role.
     *
     * @param role UserRole.RECEPTION or UserRole.RUNNER
     * @return unique Staff Login ID (e.g. REC-7K42)
     */
    public String generateStaffLoginId(UserRole role) {
        String prefix;
        if (role == UserRole.RECEPTION) {
            prefix = "REC-";
        } else if (role == UserRole.RUNNER) {
            prefix = "RUN-";
        } else if (role == UserRole.ADMIN) {
            prefix = "ADM-";
        } else {
            throw new IllegalArgumentException("Login IDs are only generated for ADMIN, RECEPTION or RUNNER roles");
        }

        for (int attempt = 0; attempt < 50; attempt++) {
            StringBuilder sb = new StringBuilder(prefix);
            for (int i = 0; i < CODE_LENGTH; i++) {
                int index = RANDOM.nextInt(CHARSET.length());
                sb.append(CHARSET.charAt(index));
            }
            String candidate = sb.toString();
            if (!userRepository.existsByStaffLoginId(candidate)) {
                return candidate;
            }
        }

        // Fallback with timestamp suffix in the rare event of repeated collisions
        return prefix + System.currentTimeMillis();
    }
}
