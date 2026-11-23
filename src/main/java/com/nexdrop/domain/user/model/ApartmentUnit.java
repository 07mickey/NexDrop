package com.nexdrop.domain.user.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDateTime;

/**
 * Individual residential flat within a building and society.
 * Maps to the apartment_units table in MySQL.
 */
@Entity
@Table(
        name = "apartment_units",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_unit_building_number", columnNames = {"building_id", "unit_number"}),
                @UniqueConstraint(name = "uk_unit_society_id", columnNames = {"id", "society_id"})
        }
)
public class ApartmentUnit {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "society_id", nullable = false)
    private Society society;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "building_id", nullable = false)
    private Building building;

    @Column(name = "unit_number", nullable = false, length = 20)
    private String unitNumber;

    @Column(name = "floor_number", nullable = false)
    private int floorNumber;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    public ApartmentUnit() {
    }

    public ApartmentUnit(Society society, Building building, String unitNumber, int floorNumber) {
        this.society = society;
        this.building = building;
        this.unitNumber = unitNumber;
        this.floorNumber = floorNumber;
    }

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Society getSociety() {
        return society;
    }

    public void setSociety(Society society) {
        this.society = society;
    }

    public Building getBuilding() {
        return building;
    }

    public void setBuilding(Building building) {
        this.building = building;
    }

    public String getUnitNumber() {
        return unitNumber;
    }

    public void setUnitNumber(String unitNumber) {
        this.unitNumber = unitNumber;
    }

    public int getFloorNumber() {
        return floorNumber;
    }

    public void setFloorNumber(int floorNumber) {
        this.floorNumber = floorNumber;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof ApartmentUnit that)) return false;
        return id != null && id.equals(that.getId());
    }

    @Override
    public int hashCode() {
        return ApartmentUnit.class.hashCode();
    }

    @Override
    public String toString() {
        return "ApartmentUnit{" +
                "id=" + id +
                ", societyId=" + (society != null ? society.getId() : null) +
                ", buildingId=" + (building != null ? building.getId() : null) +
                ", unitNumber='" + unitNumber + '\'' +
                ", floorNumber=" + floorNumber +
                ", createdAt=" + createdAt +
                '}';
    }
}

