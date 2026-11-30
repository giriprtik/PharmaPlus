package np.pharmaplus.organization.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import np.pharmaplus.shared.domain.Text;

import java.time.Instant;

import static np.pharmaplus.organization.api.OrganizationLimits.*;

/**
 * API shapes for companies. Records are immutable  (~ C# records used as request/response models).
 * Validation here produces a 400 listing every bad field; the entity re-checks as a backstop.
 */
public final class CompanyDtos {

    private CompanyDtos() { }

    /** Digits, spaces, +, - only: "+977 1-4412345". */
    static final String PHONE_REGEX = "[0-9+\\- ]*";

    public record CreateCompanyRequest(
            @NotBlank @Pattern(regexp = Text.CODE_INPUT_REGEX, message = Text.CODE_INPUT_MESSAGE)
            String code,

            @NotBlank @Size(max = COMPANY_NAME_MAX)
            String name,

            @NotBlank @Pattern(regexp = "\\s*\\d{" + PAN_LENGTH + "}\\s*", message = "must be exactly 9 digits")
            String panVatNo,

            @Size(max = COMPANY_NAME_MAX) String legalName,
            @Size(max = LICENSE_MAX)      String ddaLicenseNo,
            @Size(max = ADDRESS_MAX)      String address,
            @Size(max = PHONE_MAX) @Pattern(regexp = PHONE_REGEX, message = "may contain only digits, spaces, + and -")
            String phone,
            @Size(max = EMAIL_MAX) @Email String email
    ) { }

    /**
     * code and panVatNo are absent on purpose: they are immutable.
     * version is required (optimistic locking): the value the client last saw.
     * active is a Boolean, not boolean: a missing field must be a 400, not silently "false" (= deactivate!).
     */
    public record UpdateCompanyRequest(
            @NotBlank @Size(max = COMPANY_NAME_MAX) String name,
            @Size(max = COMPANY_NAME_MAX) String legalName,
            @Size(max = LICENSE_MAX)      String ddaLicenseNo,
            @Size(max = ADDRESS_MAX)      String address,
            @Size(max = PHONE_MAX) @Pattern(regexp = PHONE_REGEX, message = "may contain only digits, spaces, + and -")
            String phone,
            @Size(max = EMAIL_MAX) @Email String email,
            @NotNull Boolean active,
            @NotNull Integer version
    ) { }

    public record CompanyResponse(
            Long id,
            String code,
            String name,
            String legalName,
            String panVatNo,
            String ddaLicenseNo,
            String address,
            String phone,
            String email,
            boolean active,
            int version,
            Instant createdAt,
            String createdBy,
            Instant updatedAt,
            String updatedBy
    ) { }
}