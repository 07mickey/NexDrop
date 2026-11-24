package com.nexdrop.domain.admin.service;

import com.nexdrop.domain.admin.dto.AdminDashboardStatsResponse;
import com.nexdrop.domain.admin.dto.CreateStaffRequest;
import com.nexdrop.domain.admin.dto.StaffUserResponse;
import com.nexdrop.domain.delivery.model.BookingStatus;
import com.nexdrop.domain.delivery.repository.DeliveryBookingRepository;
import com.nexdrop.domain.parcel.dto.ParcelHistoryResponse;
import com.nexdrop.domain.parcel.dto.ParcelResponse;
import com.nexdrop.domain.parcel.model.Parcel;
import com.nexdrop.domain.parcel.model.ParcelHistory;
import com.nexdrop.domain.parcel.model.ParcelStatus;
import com.nexdrop.domain.parcel.repository.ParcelHistoryRepository;
import com.nexdrop.domain.parcel.repository.ParcelRepository;
import com.nexdrop.domain.user.model.Society;
import com.nexdrop.domain.user.model.User;
import com.nexdrop.domain.user.model.UserRole;
import com.nexdrop.domain.user.repository.SocietyRepository;
import com.nexdrop.domain.user.repository.UserRepository;
import com.nexdrop.exception.ResourceNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * Service managing society-level administrative oversight, analytics aggregation,
 * and staff account management.
 * Strictly enforces that administrative operations NEVER reveal raw parcel OTPs.
 */
@Service
public class AdminMonitoringService {

    private final SocietyRepository societyRepository;
    private final UserRepository userRepository;
    private final ParcelRepository parcelRepository;
    private final DeliveryBookingRepository deliveryBookingRepository;
    private final ParcelHistoryRepository parcelHistoryRepository;
    private final PasswordEncoder passwordEncoder;

    public AdminMonitoringService(
            SocietyRepository societyRepository,
            UserRepository userRepository,
            ParcelRepository parcelRepository,
            DeliveryBookingRepository deliveryBookingRepository,
            ParcelHistoryRepository parcelHistoryRepository,
            PasswordEncoder passwordEncoder) {
        this.societyRepository = societyRepository;
        this.userRepository = userRepository;
        this.parcelRepository = parcelRepository;
        this.deliveryBookingRepository = deliveryBookingRepository;
        this.parcelHistoryRepository = parcelHistoryRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional(readOnly = true)
    public AdminDashboardStatsResponse getDashboardStats(Long societyId) {
        findSociety(societyId);

        List<Parcel> parcels = parcelRepository.findBySocietyId(societyId);
        long totalParcels = parcels.size();
        long storedParcels = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.RECEIVED_AT_RECEPTION || p.getStatus() == ParcelStatus.READY_FOR_PICKUP || p.getStatus() == ParcelStatus.SCHEDULED_FOR_DELIVERY || p.getStatus() == ParcelStatus.RETURNED_TO_STORAGE).count();
        long outForDelivery = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.OUT_FOR_DELIVERY).count();
        long delivered = parcels.stream().filter(p -> p.getStatus() == ParcelStatus.DELIVERED_TO_DOORSTEP || p.getStatus() == ParcelStatus.COLLECTED_AT_RECEPTION || p.getStatus() == ParcelStatus.DELIVERED_DIRECT_RESIDENT_CONFIRMED).count();

        List<User> runners = userRepository.findBySocietyIdAndRole(societyId, UserRole.RUNNER);
        long activeRunners = runners.stream().filter(User::isActive).count();

        long totalResidents = userRepository.findBySocietyIdAndRole(societyId, UserRole.RESIDENT).size();
        long totalReception = userRepository.findBySocietyIdAndRole(societyId, UserRole.RECEPTION).size();

        long activeDeliveries = deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.DISPATCHED).size()
                + deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.CONFIRMED).size();
        long completedDeliveries = deliveryBookingRepository.findBySocietyIdAndStatus(societyId, BookingStatus.COMPLETED).size();

        return new AdminDashboardStatsResponse(
                totalParcels,
                storedParcels,
                outForDelivery,
                delivered,
                activeRunners,
                totalResidents,
                totalReception,
                activeDeliveries,
                completedDeliveries
        );
    }

    @Transactional(readOnly = true)
    public List<ParcelResponse> listParcels(Long societyId) {
        findSociety(societyId);
        List<Parcel> parcels = parcelRepository.findBySocietyId(societyId);
        return parcels.stream()
                .map(this::mapToParcelResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<StaffUserResponse> listStaff(Long societyId) {
        findSociety(societyId);
        List<User> staff = new ArrayList<>();
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.RECEPTION));
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.RUNNER));
        staff.addAll(userRepository.findBySocietyIdAndRole(societyId, UserRole.ADMIN));

        return staff.stream()
                .map(StaffUserResponse::fromEntity)
                .toList();
    }

    @Transactional
    public StaffUserResponse createStaff(Long societyId, CreateStaffRequest request) {
        Society society = findSociety(societyId);

        if (request.role() != UserRole.RECEPTION && request.role() != UserRole.RUNNER) {
            throw new IllegalArgumentException("Admin can only provision RECEPTION or RUNNER staff accounts");
        }

        String phone = request.phoneNumber().trim();
        if (userRepository.existsBySocietyIdAndPhoneNumber(societyId, phone)) {
            throw new IllegalArgumentException("Phone number " + phone + " is already registered in this society");
        }

        String encodedPassword = passwordEncoder.encode(request.password());
        User user = new User(
                society,
                null,
                phone,
                request.email() != null ? request.email().trim() : null,
                encodedPassword,
                request.fullName().trim(),
                request.role()
        );

        User saved = userRepository.save(user);
        return StaffUserResponse.fromEntity(saved);
    }

    @Transactional
    public StaffUserResponse toggleStaffStatus(Long societyId, Long staffUserId) {
        findSociety(societyId);
        User user = userRepository.findByIdAndSocietyId(staffUserId, societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user not found: " + staffUserId));

        if (user.getRole() == UserRole.RESIDENT) {
            throw new IllegalArgumentException("Target user is not a staff member");
        }

        user.setActive(!user.isActive());
        User saved = userRepository.save(user);
        return StaffUserResponse.fromEntity(saved);
    }

    private Society findSociety(Long societyId) {
        return societyRepository.findById(societyId)
                .orElseThrow(() -> new ResourceNotFoundException("Society not found: " + societyId));
    }

    private ParcelResponse mapToParcelResponse(Parcel p) {
        return new ParcelResponse(
                p.getId(),
                p.getSociety().getId(),
                p.getUnit().getId(),
                p.getUnit().getUnitNumber(),
                p.getResident().getId(),
                p.getResident().getFullName(),
                p.getTrackingNumber(),
                p.getCourierPartner(),
                p.getVendorName(),
                p.getItemDescription(),
                p.getDeliveryRestriction(),
                p.getStatus(),
                p.getHoldingLocation(),
                p.getExpectedDate(),
                p.getReceivedAt(),
                p.getDeliveredAt(),
                p.getCreatedAt(),
                p.getUpdatedAt(),
                List.of(),
                null // Raw OTP is strictly NULL for admin
        );
    }
}
