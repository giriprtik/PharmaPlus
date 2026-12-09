package np.pharmaplus.catalog.api;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class CustomFieldDtos {

    private CustomFieldDtos() {}

    public record CustomFieldView(long id, String code, String name, CustomFieldType type, List<String> options,
                                  boolean required, int sortOrder, boolean active, long version) {}

    /** options: SELECT only (1–30, each ≤ 100, unique ignoring case). */
    public record CreateCustomFieldRequest(@NotBlank @Size(max = 40) String code, @NotBlank @Size(max = 100) String name,
                                           @NotNull CustomFieldType type,
                                           @Size(max = 30) List<@NotBlank @Size(max = 100) String> options,
                                           boolean required, @Min(0) @Max(999) int sortOrder) {}

    /** Code and type never change; options may be added or reordered, not removed or renamed. */
    public record UpdateCustomFieldRequest(@NotBlank @Size(max = 100) String name,
                                           @Size(max = 30) List<@NotBlank @Size(max = 100) String> options,
                                           boolean required, @Min(0) @Max(999) int sortOrder, @NotNull Long version) {}
}