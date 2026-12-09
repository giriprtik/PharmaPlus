package np.pharmaplus.procurement.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public final class SupplierDtos {

    private SupplierDtos() {}

    public record PageView<T>(List<T> items, int page, int size, long total) {}

    public record SupplierView(long id, String code, String name, String panVatNo, String ddaLicenseNo, String address,
                               String phone, String email, String contactPerson, boolean active, long version) {}

    /** panVatNo may contain spaces or dashes as typed; stored as 9 digits. */
    public record CreateSupplierRequest(@NotBlank @Size(max = 30) String code, @NotBlank @Size(max = 200) String name,
                                        @NotBlank @Size(max = 20) String panVatNo, @Size(max = 50) String ddaLicenseNo,
                                        @Size(max = 300) String address, @Size(max = 20) String phone,
                                        @Size(max = 254) String email, @Size(max = 100) String contactPerson) {}

    /** The code never changes; a mistyped PAN can be corrected (audited). */
    public record UpdateSupplierRequest(@NotBlank @Size(max = 200) String name, @NotBlank @Size(max = 20) String panVatNo,
                                        @Size(max = 50) String ddaLicenseNo, @Size(max = 300) String address,
                                        @Size(max = 20) String phone, @Size(max = 254) String email,
                                        @Size(max = 100) String contactPerson, @NotNull Long version) {}
}