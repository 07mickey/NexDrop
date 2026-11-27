package com.nexdrop.domain.platform.dto;

public record AdminPasswordRequestActionResponse(
        AdminPasswordRequestResponse request,
        String message,
        SocietyAdminResetResponse reset
) { }
