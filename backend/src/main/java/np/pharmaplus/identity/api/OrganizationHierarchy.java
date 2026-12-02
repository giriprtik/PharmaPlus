package np.pharmaplus.identity.api;

/** "Is X inside Y?" Implemented by the organization module; used only for READ looking up. */
public interface OrganizationHierarchy {

    boolean branchInCompany(long branchId, long companyId);

    boolean locationInBranch(long locationId, long branchId);

    boolean locationInCompany(long locationId, long companyId);
}