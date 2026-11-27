package com.nexdrop.domain.platform.dto;

public record AdminPasswordRequestSubmittedResponse(String message) {
    public static final String GENERIC_MESSAGE =
            "Request received. If eligible, it will be reviewed by the Platform Owner.";
}
