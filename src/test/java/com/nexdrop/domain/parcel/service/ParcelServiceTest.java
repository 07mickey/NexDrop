package com.nexdrop.domain.parcel.service;

import com.nexdrop.domain.parcel.dto.DirectDeliveryConfirmRequest;
import com.nexdrop.domain.parcel.dto.ParcelHistoryResponse;
import com.nexdrop.domain.parcel.dto.ParcelIntakeRequest;
import com.nexdrop.domain.parcel.dto.ParcelPhotoDto;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.dto.PreRegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.RegisterParcelRequest;
import com.nexdrop.domain.parcel.dto.ReturnToStorageRequest;
import com.nexdrop.domain.parcel.exception.DeliveryRestrictionViolationException;
import com.nexdrop.domain.parcel.exception.DuplicateParcelException;
import com.nexdrop.domain.parcel.exception.InvalidParcelStateException;
import com.nexdrop.domain.parcel.exception.ParcelAccessDeniedException;
import com.nexdrop.domain.parcel.exception.ParcelNotFoundException;
import com.nexdrop.domain.parcel.model.DeliveryRestriction;
import com.nexdrop.domain.parcel.model.IntakeType;
import com.nexdrop.domain.parcel.model.PackageCondition;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.model.PhotoType;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelIntakeRepository;
import com.nexdrop.domain.parcel.repository.ParcelPhotoRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.ApartmentUnit;
import com.nexdrop.domain.user.model.Building;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.ApartmentUnitRepository;
import com.nexdrop.domain.user.repository.BuildingRepository;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
@ActiveProfiles("test")
class ParcelServiceTest {

    @Autowired
    private SocietyRepository societyRepository;

    @Autowired
    private BuildingRepository buildingRepository;

    @Autowired
    private ApartmentUnitRepository unitRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ParcelRepository parcelRepository;

    @Autowired
    private ParcelIntakeRepository intakeRepository;

    @Autowired
    private ParcelPhotoRepository photoRepository;

    @Autowired
    private ParcelHistoryRepository historyRepository;

    @Autowired
    private ParcelService parcelService;

    private Society society;
    private Society otherSociety;
    private Building building;
    private ApartmentUnit unit101;
    private ApartmentUnit unit102;
    private User resident1;
    private User resident2;
    private User staff;
    private User runner;

    @BeforeEach
    void setUp() {
        society = societyRepository.save(new Society("Palm Meadows", "PM-01", "Whitefield", "Bangalore"));
        otherSociety = societyRepository.save(new Society("Silver Oak", "SO-02", "Sarjapur", "Bangalore"));

        building = buildingRepository.save(new Building(society, "Block A", 5));
        unit101 = unitRepository.save(new ApartmentUnit(society, building, "101", 1));
        unit102 = unitRepository.save(new ApartmentUnit(society, building, "102", 1));

        resident1 = userRepository.save(new User(society, unit101, "+919800000001", "res1@pm.com",
                "$2a$10$hash123", "Arun Resident", UserRole.RESIDENT));
        resident2 = userRepository.save(new User(society, unit102, "+919800000002", "res2@pm.com",
                "$2a$10$hash123", "Bhavna Resident", UserRole.RESIDENT));

        staff = userRepository.save(new User(society, null, "+919800000003", "staff@pm.com",
                "$2a$10$hash123", "Suresh Reception", UserRole.RECEPTION));
        runner = userRepository.save(new User(society, null, "+919800000004", "runner@pm.com",
                "$2a$10$hash123", "Ravi Runner", UserRole.RUNNER));
    }

    @Test
    @DisplayName("Should successfully register received parcel with intake details, photos and history")
    void shouldRegisterReceivedParcelSuccessfully() {
        ParcelPhotoDto photoDto = new ParcelPhotoDto(
                "uploads/parcel-photos/box1.jpg", "box1.jpg", 204800L, "image/jpeg",
                "sha256checksumvalue1234567890abcdef", PhotoType.INTAKE_CONDITION
        );

        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-AMZ-001", "Amazon", "Cloudtail", "Wireless Headphones",
                DeliveryRestriction.STANDARD, "RACK-B2", PackageCondition.INTACT,
                "Package received in good shape", List.of(photoDto)
        );

        ParcelResponse response = parcelService.registerReceivedParcel(request);

        assertThat(response.id()).isNotNull();
        assertThat(response.status()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(response.holdingLocation()).isEqualTo("RACK-B2");
        assertThat(response.deliveryRestriction()).isEqualTo(DeliveryRestriction.STANDARD);
        assertThat(response.receivedAt()).isNotNull();
        assertThat(response.latestIntake()).isNotNull();
        assertThat(response.latestIntake().conditionStatus()).isEqualTo(PackageCondition.INTACT);
        assertThat(response.latestIntake().holdingRack()).isEqualTo("RACK-B2");
        assertThat(response.photos()).hasSize(1);
        assertThat(response.photos().get(0).photoType()).isEqualTo(PhotoType.INTAKE_CONDITION);

        // Verify history
        List<ParcelHistoryResponse> history = parcelService.getParcelHistory(response.id(), society.getId(), staff.getId(), true);
        assertThat(history).hasSize(1);
        assertThat(history.get(0).fromStatus()).isNull();
        assertThat(history.get(0).toStatus()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(history.get(0).actorRole()).isEqualTo(UserRole.RECEPTION);
    }

    @Test
    @DisplayName("Should reject reception intake for OPEN_BOX and CUSTOMER_ONLY parcels")
    void shouldRejectReceptionIntakeForRestrictedParcels() {
        RegisterParcelRequest openBoxRequest = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-OPENBOX-01", "Flipkart", "Seller", "Smart TV",
                DeliveryRestriction.OPEN_BOX, "RACK-1", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(openBoxRequest))
                .isInstanceOf(DeliveryRestrictionViolationException.class)
                .hasMessageContaining("strictly prohibited for OPEN_BOX");

        RegisterParcelRequest customerOnlyRequest = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-CUSTONLY-01", "BlueDart", "Bank", "Credit Card",
                DeliveryRestriction.CUSTOMER_ONLY, "RACK-1", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(customerOnlyRequest))
                .isInstanceOf(DeliveryRestrictionViolationException.class)
                .hasMessageContaining("strictly prohibited for CUSTOMER_ONLY");
    }

    @Test
    @DisplayName("Should reject duplicate active parcel registration")
    void shouldRejectDuplicateActiveParcelRegistration() {
        RegisterParcelRequest request1 = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-DUP-001", "Delhivery", "VendorA", "Item 1",
                DeliveryRestriction.STANDARD, "RACK-A1", PackageCondition.INTACT,
                null, null
        );
        parcelService.registerReceivedParcel(request1);

        RegisterParcelRequest duplicateRequest = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-DUP-001", "Delhivery", "VendorB", "Item 2",
                DeliveryRestriction.STANDARD, "RACK-A2", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(duplicateRequest))
                .isInstanceOf(DuplicateParcelException.class)
                .hasMessageContaining("Active parcel already exists for tracking number TRK-DUP-001");
    }

    @Test
    @DisplayName("Should reject parcel registration when resident unit does not match unitId")
    void shouldRejectMismatchedResidentAndUnit() {
        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit102.getId(), resident1.getId(), staff.getId(), // resident1 belongs to unit101, not unit102!
                "TRK-MISMATCH-1", "BlueDart", "Vendor", "Item",
                DeliveryRestriction.STANDARD, "RACK-A", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not the specified unit");
    }

    @Test
    @DisplayName("Should reject parcel registration by non-staff user")
    void shouldRejectRegistrationByNonStaffUser() {
        RegisterParcelRequest request = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), runner.getId(), // runner is not reception/admin!
                "TRK-ROLE-1", "BlueDart", "Vendor", "Item",
                DeliveryRestriction.STANDARD, "RACK-A", PackageCondition.INTACT,
                null, null
        );

        assertThatThrownBy(() -> parcelService.registerReceivedParcel(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("requires RECEPTION or ADMIN role");
    }

    @Test
    @DisplayName("Should successfully pre-register expected parcel and subsequently record reception intake")
    void shouldPreRegisterExpectedParcelAndIntake() {
        PreRegisterParcelRequest preRegRequest = new PreRegisterParcelRequest(
                society.getId(), resident1.getId(), unit101.getId(),
                "TRK-EXPECTED-1", "Ekart", "Myntra", "Sneakers",
                DeliveryRestriction.STANDARD, LocalDate.now().plusDays(1)
        );

        ParcelResponse expectedParcel = parcelService.preRegisterExpectedParcel(preRegRequest);
        assertThat(expectedParcel.status()).isEqualTo(ParcelStatus.EXPECTED);
        assertThat(expectedParcel.holdingLocation()).isNull();

        // Now courier arrives: reception performs intake
        ParcelIntakeRequest intakeRequest = new ParcelIntakeRequest(
                society.getId(), staff.getId(), "RACK-MYNTRA-1",
                PackageCondition.INTACT, "Received from Ekart courier", List.of()
        );

        ParcelResponse intakenParcel = parcelService.recordReceptionIntake(expectedParcel.id(), intakeRequest);
        assertThat(intakenParcel.status()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(intakenParcel.holdingLocation()).isEqualTo("RACK-MYNTRA-1");
        assertThat(intakenParcel.latestIntake()).isNotNull();

        List<ParcelHistoryResponse> history = parcelService.getParcelHistory(expectedParcel.id(), society.getId(), staff.getId(), true);
        assertThat(history).hasSize(2);
        assertThat(history.get(0).toStatus()).isEqualTo(ParcelStatus.EXPECTED);
        assertThat(history.get(1).fromStatus()).isEqualTo(ParcelStatus.EXPECTED);
        assertThat(history.get(1).toStatus()).isEqualTo(ParcelStatus.RECEIVED_AT_RECEPTION);
    }

    @Test
    @DisplayName("Should reject intake of expected parcel if restriction is OPEN_BOX or CUSTOMER_ONLY")
    void shouldRejectIntakeOfRestrictedExpectedParcel() {
        PreRegisterParcelRequest preReg = new PreRegisterParcelRequest(
                society.getId(), resident1.getId(), unit101.getId(),
                "TRK-EXP-OPENBOX", "Amazon", "Appario", "Laptop",
                DeliveryRestriction.OPEN_BOX, LocalDate.now().plusDays(1)
        );
        ParcelResponse expected = parcelService.preRegisterExpectedParcel(preReg);

        ParcelIntakeRequest intakeRequest = new ParcelIntakeRequest(
                society.getId(), staff.getId(), "RACK-1",
                PackageCondition.INTACT, null, null
        );

        assertThatThrownBy(() -> parcelService.recordReceptionIntake(expected.id(), intakeRequest))
                .isInstanceOf(DeliveryRestrictionViolationException.class)
                .hasMessageContaining("strictly prohibited for OPEN_BOX");
    }

    @Test
    @DisplayName("Should allow resident to confirm direct delivery for OPEN_BOX or expected parcel")
    void shouldAllowResidentToConfirmDirectDelivery() {
        PreRegisterParcelRequest preReg = new PreRegisterParcelRequest(
                society.getId(), resident1.getId(), unit101.getId(),
                "TRK-DIRECT-1", "Delhivery", "Samsung", "Mobile Phone",
                DeliveryRestriction.CUSTOMER_ONLY, LocalDate.now()
        );
        ParcelResponse expected = parcelService.preRegisterExpectedParcel(preReg);

        DirectDeliveryConfirmRequest confirmRequest = new DirectDeliveryConfirmRequest(
                society.getId(), resident1.getId(), "Received directly from driver at tower gate"
        );

        ParcelResponse confirmed = parcelService.confirmDirectDelivery(expected.id(), confirmRequest);
        assertThat(confirmed.status()).isEqualTo(ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED);
        assertThat(confirmed.deliveredAt()).isNotNull();

        List<ParcelHistoryResponse> history = parcelService.getParcelHistory(expected.id(), society.getId(), resident1.getId(), false);
        assertThat(history).hasSize(2);
        assertThat(history.get(1).toStatus()).isEqualTo(ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED);
    }

    @Test
    @DisplayName("Should prevent resident from confirming direct delivery for another resident's parcel")
    void shouldPreventCrossResidentDirectDeliveryConfirmation() {
        PreRegisterParcelRequest preReg = new PreRegisterParcelRequest(
                society.getId(), resident1.getId(), unit101.getId(),
                "TRK-DIRECT-RES1", "Courier", "Vendor", "Item",
                DeliveryRestriction.STANDARD, LocalDate.now()
        );
        ParcelResponse expected = parcelService.preRegisterExpectedParcel(preReg);

        DirectDeliveryConfirmRequest confirmRequest = new DirectDeliveryConfirmRequest(
                society.getId(), resident2.getId(), "Malicious confirmation" // resident2 is NOT resident1!
        );

        assertThatThrownBy(() -> parcelService.confirmDirectDelivery(expected.id(), confirmRequest))
                .isInstanceOf(ParcelAccessDeniedException.class)
                .hasMessageContaining("does not own parcel");
    }

    @Test
    @DisplayName("Should successfully return failed delivery parcel to reception storage")
    void shouldReturnFailedDeliveryParcelToStorage() {
        RegisterParcelRequest reg = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-RETURN-1", "BlueDart", "Seller", "Clothes",
                DeliveryRestriction.STANDARD, "RACK-1", PackageCondition.INTACT,
                null, null
        );
        ParcelResponse registered = parcelService.registerReceivedParcel(reg);

        // Manually simulate delivery attempt failure transition to DELIVERY_FAILED
        Parcel parcel = parcelRepository.findById(registered.id()).orElseThrow();
        parcel.setStatus(ParcelStatus.DELIVERY_FAILED);
        parcelRepository.save(parcel);

        ReturnToStorageRequest returnReq = new ReturnToStorageRequest(
                society.getId(), staff.getId(), "RACK-RETURN-BAY",
                PackageCondition.INTACT, "Resident was not available at flat"
        );

        ParcelResponse returned = parcelService.returnToStorage(registered.id(), returnReq);
        assertThat(returned.status()).isEqualTo(ParcelStatus.RETURNED_TO_STORAGE);
        assertThat(returned.holdingLocation()).isEqualTo("RACK-RETURN-BAY");
        assertThat(returned.latestIntake().intakeType()).isEqualTo(IntakeType.RETURN_TO_STORAGE);
    }

    @Test
    @DisplayName("Should prevent returning parcel to storage if not in DELIVERY_FAILED or OUT_FOR_DELIVERY status")
    void shouldPreventInvalidReturnToStorage() {
        RegisterParcelRequest reg = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-INVALID-RETURN", "BlueDart", "Seller", "Clothes",
                DeliveryRestriction.STANDARD, "RACK-1", PackageCondition.INTACT,
                null, null
        );
        ParcelResponse registered = parcelService.registerReceivedParcel(reg);

        ReturnToStorageRequest returnReq = new ReturnToStorageRequest(
                society.getId(), staff.getId(), "RACK-RETURN-BAY",
                PackageCondition.INTACT, null
        );

        // Registered is in RECEIVED_AT_RECEPTION, not DELIVERY_FAILED
        assertThatThrownBy(() -> parcelService.returnToStorage(registered.id(), returnReq))
                .isInstanceOf(InvalidParcelStateException.class)
                .hasMessageContaining("Cannot return parcel");
    }

    @Test
    @DisplayName("Should prevent resident from viewing another resident's parcel details")
    void shouldPreventCrossResidentParcelViewing() {
        RegisterParcelRequest reg = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-SEC-001", "BlueDart", "Vendor", "Confidential Docs",
                DeliveryRestriction.STANDARD, "RACK-SEC", PackageCondition.INTACT,
                null, null
        );
        ParcelResponse registered = parcelService.registerReceivedParcel(reg);

        // Resident 1 can view
        ParcelResponse r1View = parcelService.getParcelDetails(registered.id(), society.getId(), resident1.getId(), false);
        assertThat(r1View).isNotNull();

        // Staff can view
        ParcelResponse staffView = parcelService.getParcelDetails(registered.id(), society.getId(), staff.getId(), true);
        assertThat(staffView).isNotNull();

        // Resident 2 cannot view
        assertThatThrownBy(() -> parcelService.getParcelDetails(registered.id(), society.getId(), resident2.getId(), false))
                .isInstanceOf(ParcelAccessDeniedException.class)
                .hasMessageContaining("Access denied");
    }

    @Test
    @DisplayName("Should reject parcel operations across different societies")
    void shouldRejectCrossSocietyAccess() {
        RegisterParcelRequest reg = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-SOC-001", "BlueDart", "Vendor", "Item",
                DeliveryRestriction.STANDARD, "RACK-1", PackageCondition.INTACT,
                null, null
        );
        ParcelResponse registered = parcelService.registerReceivedParcel(reg);

        // Querying with otherSociety id must fail with 404
        assertThatThrownBy(() -> parcelService.getParcelDetails(registered.id(), otherSociety.getId(), resident1.getId(), false))
                .isInstanceOf(ParcelNotFoundException.class);
    }

    @Test
    @DisplayName("Should list resident parcels and filter by status")
    void shouldListResidentParcelsWithFilter() {
        RegisterParcelRequest reg1 = new RegisterParcelRequest(
                society.getId(), unit101.getId(), resident1.getId(), staff.getId(),
                "TRK-LIST-1", "BlueDart", "VendorA", "Item 1",
                DeliveryRestriction.STANDARD, "RACK-1", PackageCondition.INTACT,
                null, null
        );
        parcelService.registerReceivedParcel(reg1);

        PreRegisterParcelRequest reg2 = new PreRegisterParcelRequest(
                society.getId(), resident1.getId(), unit101.getId(),
                "TRK-LIST-2", "Amazon", "VendorB", "Item 2",
                DeliveryRestriction.STANDARD, LocalDate.now()
        );
        parcelService.preRegisterExpectedParcel(reg2);

        List<ParcelResponse> allResidentParcels = parcelService.listResidentParcels(society.getId(), resident1.getId(), null);
        assertThat(allResidentParcels).hasSize(2);

        List<ParcelResponse> expectedOnly = parcelService.listResidentParcels(society.getId(), resident1.getId(), ParcelStatus.EXPECTED);
        assertThat(expectedOnly).hasSize(1);
        assertThat(expectedOnly.get(0).trackingNumber()).isEqualTo("TRK-LIST-2");

        List<ParcelResponse> receivedOnly = parcelService.listResidentParcels(society.getId(), resident1.getId(), ParcelStatus.RECEIVED_AT_RECEPTION);
        assertThat(receivedOnly).hasSize(1);
        assertThat(receivedOnly.get(0).trackingNumber()).isEqualTo("TRK-LIST-1");
    }
}
