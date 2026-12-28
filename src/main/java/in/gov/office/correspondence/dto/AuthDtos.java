package in.gov.office.correspondence.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class AuthDtos {
    private AuthDtos() {}

    public record LoginRequest(
        @NotBlank String username,
        @NotBlank String password
    ) {}

    public record UserInfo(
        String username,
        String role,
        String displayName,
        String karyasan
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
}
