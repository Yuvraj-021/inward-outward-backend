package in.gov.office.correspondence.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
        @NotBlank String username,
        @NotBlank String password,
        String regionId,
        String subKaryasan
    ) {}

    public record UserInfo(
        String username,
        String role,
        String displayName,
        String karyasan,
        String regionId,
        String regionName,
        String officeName,
        int activeYear,
        String subKaryasan
    ) {}

    public record LoginResponse(
        String token,
        UserInfo user
    ) {}

    public record KaryasanActionRequest(
        LocalDate actionDate,
        @NotBlank String decision,
        @Size(max = 2000) String remarks,
        boolean reminderEnabled,
        LocalDate reminderDate
    ) {}

    public record CreateRegionRequest(
        @NotBlank String officeName,
        @NotBlank String regionName,
        Integer year
    ) {}

    public record CreateYearRequest(
        @NotBlank String regionId,
        int year,
        boolean setActive
    ) {}

    public record CreateUserRequest(
        @NotBlank String username,
        @NotBlank String password,
        @NotBlank String role,
        @NotBlank String displayName,
        String karyasan,
        String regionId
    ) {}
}
