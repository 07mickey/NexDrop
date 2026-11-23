package com.nexdrop.config;

import com.nexdrop.domain.delivery.repository.DeliverySlotRepository;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.security.crypto.AesGcmCryptoService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Empirical safety tests for Demo Data Initialization and fail-fast cryptographic key validation.
 */
@SpringBootTest
@ActiveProfiles({"test", "demo"})
public class DemoDataInitializerTest {

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    private DemoDataInitializer demoDataInitializer;

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private DeliverySlotRepository slotRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    @DisplayName("Scenario 2: Explicit demo startup creates intended demonstration data")
    @Transactional
    void shouldCreateIntendedDemoDataWhenDemoProfileActive() {
        demoDataInitializer.onApplicationReady();

        // Verify Society
        assertThat(societyRepository.findByCode("PO-01")).isPresent();

        // Verify Building and Unit
        Long societyId = societyRepository.findByCode("PO-01").get().getId();
        assertThat(buildingRepository.findBySocietyIdAndName(societyId, "Tower B")).isPresent();
        Long buildingId = buildingRepository.findBySocietyIdAndName(societyId, "Tower B").get().getId();
        assertThat(unitRepository.findByBuildingIdAndUnitNumber(buildingId, "304")).isPresent();

        // Verify 4 Demo Roles
        Optional<User> staff = userRepository.findBySocietyIdAndPhoneNumber(societyId, "+919100000001");
        assertThat(staff).isPresent();
        assertThat(staff.get().getRole()).isEqualTo(UserRole.RECEPTION);
        assertThat(passwordEncoder.matches("StaffPass123!", staff.get().getPasswordHash())).isTrue();

        Optional<User> resident = userRepository.findBySocietyIdAndPhoneNumber(societyId, "+919200000002");
        assertThat(resident).isPresent();
        assertThat(resident.get().getRole()).isEqualTo(UserRole.RESIDENT);
        assertThat(resident.get().getUnit()).isNotNull();
        assertThat(passwordEncoder.matches("ResidentPass123!", resident.get().getPasswordHash())).isTrue();

        Optional<User> runner = userRepository.findBySocietyIdAndPhoneNumber(societyId, "+919300000003");
        assertThat(runner).isPresent();
        assertThat(runner.get().getRole()).isEqualTo(UserRole.RUNNER);
        assertThat(passwordEncoder.matches("RunnerPass123!", runner.get().getPasswordHash())).isTrue();

        Optional<User> admin = userRepository.findBySocietyIdAndPhoneNumber(societyId, "+919400000004");
        assertThat(admin).isPresent();
        assertThat(admin.get().getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(passwordEncoder.matches("AdminPass123!", admin.get().getPasswordHash())).isTrue();

        // Verify Delivery Slots exist
        long slotCount = slotRepository.count();
        assertThat(slotCount).isGreaterThanOrEqualTo(16); // 2 slots per day * 8 days
    }

    @Test
    @DisplayName("Scenario 3: Repeated demo startup does not create duplicate entities or modify data")
    @Transactional
    void shouldBeIdempotentOnRepeatedRuns() {
        demoDataInitializer.onApplicationReady();

        long initialSocieties = societyRepository.count();
        long initialBuildings = buildingRepository.count();
        long initialUnits = unitRepository.count();
        long initialUsers = userRepository.count();
        long initialSlots = slotRepository.count();

        // Execute initializer a second time
        demoDataInitializer.onApplicationReady();

        assertThat(societyRepository.count()).isEqualTo(initialSocieties);
        assertThat(buildingRepository.count()).isEqualTo(initialBuildings);
        assertThat(unitRepository.count()).isEqualTo(initialUnits);
        assertThat(userRepository.count()).isEqualTo(initialUsers);
        assertThat(slotRepository.count()).isEqualTo(initialSlots);
    }

    @Test
    @DisplayName("Scenario 5: Missing or invalid OTP encryption key prevents unsafe startup")
    void shouldFailFastWhenOtpEncryptionKeyIsMissingOrInvalid() {
        // Missing / empty key
        assertThatThrownBy(() -> new AesGcmCryptoService(""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Courier OTP master encryption key is not configured");

        assertThatThrownBy(() -> new AesGcmCryptoService((String) null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Courier OTP master encryption key is not configured");

        // Invalid key length
        assertThatThrownBy(() -> new AesGcmCryptoService("hex:0123456789abcdef"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must contain exactly 64 hexadecimal characters");

        // Missing required prefix
        assertThatThrownBy(() -> new AesGcmCryptoService("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("must be explicitly prefixed with 'hex:' or 'base64:'");
    }
}
