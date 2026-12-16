package com.devicemon.user.dto;

import com.devicemon.events.UserRole;
import com.devicemon.user.enums.ActivityStatus;
import com.devicemon.user.entity.User;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.UUID;

public final class UserDtos {

    static final String E164 = "^\\+[1-9]\\d{6,14}$";
    static final String LANGUAGE_TAG = "^[a-z]{2,3}(-[A-Z]{2})?$";
    static final String CURRENCY = "^[A-Za-z]{3}$";

    private UserDtos() {
    }

    public record CreateUserRequest(
            @NotBlank @Email @Size(max = 320) String email,
            @NotBlank @Size(min = 12, max = 128) String initialPassword,
            @NotNull UserRole role,
            UUID customerOrgId,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 200) String jobTitle,
            @Size(max = 200) String companyName,   // ignored for CUSTOMER users: organization name is used
            @NotNull @Pattern(regexp = CURRENCY) String currencyCode,
            @NotNull @Pattern(regexp = LANGUAGE_TAG) String language,
            @Pattern(regexp = E164, message = "must be E.164, e.g. +37491123456") String phoneNumber) {

        public ProfileCommand profile() {
            return new ProfileCommand(name, jobTitle, companyName, currencyCode, language, phoneNumber);
        }
    }

    public record UpdateProfileRequest(
            @NotBlank @Size(max = 200) String name,
            @Size(max = 200) String jobTitle,
            @Size(max = 200) String companyName,   // ignored for CUSTOMER users: organization name is used
            @NotNull @Pattern(regexp = CURRENCY) String currencyCode,
            @NotNull @Pattern(regexp = LANGUAGE_TAG) String language,
            @Pattern(regexp = E164, message = "must be E.164, e.g. +37491123456") String phoneNumber) {

        public ProfileCommand profile() {
            return new ProfileCommand(name, jobTitle, companyName, currencyCode, language, phoneNumber);
        }
    }

    /** customerOrgId: required when role is CUSTOMER, must be null otherwise. */
    public record ChangeRoleRequest(@NotNull UserRole role, UUID customerOrgId) {
    }

    public record ChangeStatusRequest(@NotNull ActivityStatus activityStatus) {
    }

    public record UserResponse(
            UUID id,
            String name,
            String email,
            Instant loginTime,
            String jobTitle,
            String companyName,
            String currencyCode,
            String currencyName,
            String language,
            ActivityStatus activityStatus,
            UserRole role,
            UUID customerOrgId,
            String phoneNumber,
            long version,
            Instant createdAt,
            Instant updatedAt) {

        public static UserResponse from(User u) {
            return new UserResponse(u.getId(), u.getName(), u.getEmail(), u.getLoginTime(), u.getJobTitle(),
                    u.getCompanyName(), u.getCurrencyCode(), u.getCurrencyName(), u.getLanguage(),
                    u.getActivityStatus(), u.getRole(), u.getCustomerOrgId(), u.getPhoneNumber(), u.getVersion(), u.getCreatedAt(),
                    u.getUpdatedAt());
        }
    }
}
