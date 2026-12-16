package com.devicemon.user.dto;

public record ProfileCommand(String name, String jobTitle, String companyName, String currencyCode,
                             String language, String phoneNumber) {
}
