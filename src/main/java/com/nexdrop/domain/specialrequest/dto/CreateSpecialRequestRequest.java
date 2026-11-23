package com.nexdrop.domain.specialrequest.dto;

import com.nexdrop.domain.specialrequest.model.SpecialRequestCategory;
import com.nexdrop.domain.specialrequest.model.SpecialRequestPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateSpecialRequestRequest(
        @NotNull(message = "Special request category is required")
        SpecialRequestCategory category,

        @NotBlank(message = "Request description must not be blank")
        @Size(max = 2000, message = "Description cannot exceed 2000 characters")
        String description,

        Long parcelId,

        SpecialRequestPriority priority
) {
}
