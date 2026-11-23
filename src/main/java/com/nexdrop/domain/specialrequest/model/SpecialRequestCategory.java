package com.nexdrop.domain.specialrequest.model;

public enum SpecialRequestCategory {
    FRAGILE_HANDLING("Fragile Parcel Handling"),
    HEAVY_LIFT_ASSISTANCE("Heavy Parcel or Luggage Assistance"),
    TEMPERATURE_SENSITIVE("Cold Storage / Perishable Hold"),
    HIGH_VALUE_HOLD("High-Value / Secure Locker Hold"),
    CUSTOM_INSPECTION("Custom Gate Inspection"),
    OTHER_SPECIAL_CARE("Other Special Handling");

    private final String displayName;

    SpecialRequestCategory(String displayName) {
        this.displayName = displayName;
    }

    public String getDisplayName() {
        return displayName;
    }
}
