package np.pharmaplus.organization.internal;

import np.pharmaplus.organization.api.BranchDtos.BranchResponse;
import np.pharmaplus.organization.api.CompanyDtos.CompanyResponse;
import np.pharmaplus.organization.api.LocationDtos.LocationResponse;

/**
 * Entity -> response DTO. Lives in internal because it needs the entities;
 * api (the DTOs) never sees an entity.
 *
 * Must be called INSIDE a transaction (from the service), because getCompany()/getBranch()
 * are lazy. Reading only their id is safe: Hibernate knows a proxy's id without a query.
 */
final class OrganizationMapper {

    private OrganizationMapper() { }

    static CompanyResponse toResponse(Company c) {
        return new CompanyResponse(
                c.getId(), c.getCode(), c.getName(), c.getLegalName(), c.getPanVatNo(),
                c.getDdaLicenseNo(), c.getAddress(), c.getPhone(), c.getEmail(),
                c.isActive(), c.getVersion(),
                c.getCreatedAt(), c.getCreatedBy(), c.getUpdatedAt(), c.getUpdatedBy());
    }

    static BranchResponse toResponse(Branch b) {
        return new BranchResponse(
                b.getId(), b.getCompany().getId(), b.getCode(), b.getName(),
                b.getDdaLicenseNo(), b.getAddress(), b.getPhone(),
                b.isActive(), b.getVersion(),
                b.getCreatedAt(), b.getCreatedBy(), b.getUpdatedAt(), b.getUpdatedBy());
    }

    static LocationResponse toResponse(Location l) {
        return new LocationResponse(
                l.getId(), l.getBranch().getId(), l.getCode(), l.getName(),
                l.getType(), l.isAllowsSale(), l.isActive(), l.getVersion(),
                l.getCreatedAt(), l.getCreatedBy(), l.getUpdatedAt(), l.getUpdatedBy());
    }
}