package com.businessmanagementplateform.backend.dto;

public record UserProfileResponse(
        Long id,
        String firstName,
        String lastName,
        String email,
        String phone,
        String role,
        String status,
        @io.swagger.v3.oas.annotations.media.Schema(description = "Vrai quand le code PIN de caisse est choisi (responsables).")
        boolean posPinSet
) {
}