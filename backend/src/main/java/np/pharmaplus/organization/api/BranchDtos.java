package np.pharmaplus.organization.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import np.pharmaplus.shared.domain.Text;

import java.time.Instant;

import static np.pharmaplus.organization.api.OrganizationLimits.*;

/** API shapes for branches. The company comes from the URL, never from the body. */
public final class BranchDtos {

    private BranchDtos() { }

    public record CreateBranchRequest(
            @NotBlank @Pattern(regexp = Text.CODE_INPUT_REGEX, message = Text.CODE_INPUT_MESSAGE)
            String code,

            @NotBlank @Size(max = BRANCH_NAME_MAX) String name,
            @Size(max = LICENSE_MAX) String ddaLicenseNo,
            @Size(max = ADDRESS_MAX) String address,
            @Size(max = PHONE_MAX) @Pattern(regexp = CompanyDtos.PHONE_REGEX, message = "may contain only digits, spaces, + and -")
            String phone
    ) { }

    public record UpdateBranchRequest(
            @NotBlank @Size(max = BRANCH_NAME_MAX) String name,
            @Size(max = LICENSE_MAX) String ddaLicenseNo,
            @Size(max = ADDRESS_MAX) String address,
            @Size(max = PHONE_MAX) @Pattern(regexp = CompanyDtos.PHONE_REGEX, message = "may contain only digits, spaces, + and -")
            String phone,
            @NotNull Boolean active,
            @NotNull Integer version
    ) { }

    public record BranchResponse(
            Long id,
            Long companyId,
            String code,
            String name,
            String ddaLicenseNo,
            String address,
            String phone,
            boolean active,
            int version,
            Instant createdAt,
            String createdBy,
            Instant updatedAt,
            String updatedBy
    ) { }
}