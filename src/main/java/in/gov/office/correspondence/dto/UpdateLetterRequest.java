package in.gov.office.correspondence.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public record UpdateLetterRequest(
    @NotBlank @Size(max = 80) String letterNumber,
    @NotNull LocalDate letterDate,
    @NotBlank @Size(max = 200) String sender,
    @NotBlank String letterType,
    @NotBlank String karyasan,
    @NotBlank @Size(max = 500) String subject,
    @Size(max = 4000) String details,
    @NotBlank String priority
) {}
