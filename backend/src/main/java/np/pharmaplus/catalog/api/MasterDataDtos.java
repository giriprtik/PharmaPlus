package np.pharmaplus.catalog.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Units, categories, manufacturers, generics. Codes are normalised (trim, upper-case) and never change. */
public final class MasterDataDtos {

    private MasterDataDtos() {}

    public record UnitView(long id, String code, String name, boolean active, long version) {}
    public record CategoryView(long id, Long parentId, String code, String name, boolean active, long version) {}
    public record ManufacturerView(long id, String code, String name, String country, boolean active, long version) {}
    public record GenericView(long id, String code, String name, boolean active, long version) {}

    /** size is capped at 100; sorted by name, then id (stable paging). */
    public record PageView<T>(List<T> items, int page, int size, long total) {}

    public record CreateUnitRequest(@NotBlank @Size(max = 20) String code, @NotBlank @Size(max = 50) String name) {}
    public record UpdateUnitRequest(@NotBlank @Size(max = 50) String name, @NotNull Long version) {}

    public record CreateCategoryRequest(Long parentId, @NotBlank @Size(max = 30) String code,
                                        @NotBlank @Size(max = 100) String name) {}
    /** parentId null = top level. */
    public record UpdateCategoryRequest(Long parentId, @NotBlank @Size(max = 100) String name, @NotNull Long version) {}

    public record CreateManufacturerRequest(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 150) String name,
                                            @Size(max = 60) String country) {}
    public record UpdateManufacturerRequest(@NotBlank @Size(max = 150) String name, @Size(max = 60) String country,
                                            @NotNull Long version) {}

    public record CreateGenericRequest(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 150) String name) {}
    public record UpdateGenericRequest(@NotBlank @Size(max = 150) String name, @NotNull Long version) {}
}