package np.pharmaplus.organization.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import np.pharmaplus.shared.domain.Text;

import java.time.Instant;

import static np.pharmaplus.organization.api.OrganizationLimits.*;

/** API shapes for locations. The branch comes from the URL, never from the body. */
public final class LocationDtos {

    private LocationDtos() { }

    public record CreateLocationRequest(
            @NotBlank @Pattern(regexp = Text.CODE_INPUT_REGEX, message = Text.CODE_INPUT_MESSAGE)
            String code,

            @NotBlank @Size(max = LOCATION_NAME_MAX) String name,
            @NotNull LocationType type,
            @NotNull Boolean allowsSale
    ) { }

    /** type is absent on purpose: it is immutable (create a new location instead). */
    public record UpdateLocationRequest(
            @NotBlank @Size(max = LOCATION_NAME_MAX) String name,
            @NotNull Boolean allowsSale,
            @NotNull Boolean active,
            @NotNull Integer version
    ) { }

    public record LocationResponse(
            Long id,
            Long branchId,
            String code,
            String name,
            LocationType type,
            boolean allowsSale,
            boolean active,
            int version,
            Instant createdAt,
            String createdBy,
            Instant updatedAt,
            String updatedBy
    ) { }
}