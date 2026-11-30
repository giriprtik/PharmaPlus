package np.pharmaplus.organization.internal;

import np.pharmaplus.organization.api.BranchDtos.BranchResponse;
import np.pharmaplus.organization.api.BranchDtos.CreateBranchRequest;
import np.pharmaplus.organization.api.BranchDtos.UpdateBranchRequest;
import np.pharmaplus.organization.api.CompanyDtos.CompanyResponse;
import np.pharmaplus.organization.api.CompanyDtos.CreateCompanyRequest;
import np.pharmaplus.organization.api.CompanyDtos.UpdateCompanyRequest;
import np.pharmaplus.organization.api.LocationDtos.CreateLocationRequest;
import np.pharmaplus.organization.api.LocationDtos.LocationResponse;
import np.pharmaplus.organization.api.LocationDtos.UpdateLocationRequest;
import np.pharmaplus.organization.api.OrganizationErrors;
import np.pharmaplus.shared.error.BusinessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

/**
 * Business rules for company -> branch -> location.
 *
 * Every public method is one transaction (~ a unit of work ending in SaveChanges).
 * Class default: readOnly (Hibernate skips change tracking: faster reads).
 * Writes override with @Transactional. Any exception rolls the whole method back.
 *
 * Order inside every write: 1) load (scoped)  2) assertVersion  3) check rules  4) change  5) saveAndFlush  6) map.
 * Entities are mapped to DTOs here, inside the transaction: nothing lazy escapes to the controller.
 */
@Service
@Transactional(readOnly = true)
class OrganizationService {

    private static final Logger log = LoggerFactory.getLogger(OrganizationService.class);

    private final CompanyRepository companies;
    private final BranchRepository branches;
    private final LocationRepository locations;

    /** Constructor injection (~ .NET constructor DI). No @Autowired needed with a single constructor. */
    OrganizationService(CompanyRepository companies, BranchRepository branches, LocationRepository locations) {
        this.companies = companies;
        this.branches = branches;
        this.locations = locations;
    }

    // ===================================================================== companies

    public List<CompanyResponse> listCompanies() {
        return companies.findAllByOrderByCodeAsc().stream().map(OrganizationMapper::toResponse).toList();
    }

    public CompanyResponse getCompany(Long companyId) {
        return OrganizationMapper.toResponse(findCompany(companyId));
    }

    @Transactional
    public CompanyResponse createCompany(CreateCompanyRequest request) {
        Company company = new Company(request.code(), request.name(), request.panVatNo());   // normalises code/PAN
        company.updateDetails(request.legalName(), request.ddaLicenseNo(), request.address(),
                request.phone(), request.email());

        if (companies.existsByCode(company.getCode())) {
            throw duplicateCode("Company", company.getCode());
        }
        if (companies.existsByPanVatNo(company.getPanVatNo())) {
            throw new BusinessException(OrganizationErrors.DUPLICATE_PAN,
                    "A company with PAN " + company.getPanVatNo() + " already exists",
                    Map.of("panVatNo", company.getPanVatNo()));
        }

        Company saved = companies.saveAndFlush(company);
        log.info("Company {} created (id {})", saved.getCode(), saved.getId());
        return OrganizationMapper.toResponse(saved);
    }

    @Transactional
    public CompanyResponse updateCompany(Long companyId, UpdateCompanyRequest request) {
        Company company = findCompany(companyId);
        company.assertVersion(request.version());

        boolean deactivating = company.isActive() && !request.active();
        if (deactivating && branches.existsByCompanyIdAndActiveTrue(companyId)) {
            throw new BusinessException(OrganizationErrors.HAS_ACTIVE_CHILDREN,
                    "Deactivate all branches of company " + company.getCode() + " first",
                    Map.of("companyCode", company.getCode()));
        }

        company.rename(request.name());
        company.updateDetails(request.legalName(), request.ddaLicenseNo(), request.address(),
                request.phone(), request.email());
        if (request.active()) company.activate(); else company.deactivate();

        return OrganizationMapper.toResponse(companies.saveAndFlush(company));
    }

    // ===================================================================== branches

    public List<BranchResponse> listBranches(Long companyId) {
        findCompany(companyId);   // 404 for an unknown company, rather than an empty list
        return branches.findByCompanyIdOrderByCodeAsc(companyId).stream().map(OrganizationMapper::toResponse).toList();
    }

    public BranchResponse getBranch(Long companyId, Long branchId) {
        return OrganizationMapper.toResponse(findBranch(companyId, branchId));
    }

    @Transactional
    public BranchResponse createBranch(Long companyId, CreateBranchRequest request) {
        Company company = findCompany(companyId);
        if (!company.isActive()) {
            throw parentInactive("company", company.getCode());
        }

        Branch branch = new Branch(company, request.code(), request.name());
        branch.updateDetails(request.ddaLicenseNo(), request.address(), request.phone());

        if (branches.existsByCompanyIdAndCode(companyId, branch.getCode())) {
            throw duplicateCode("Branch", branch.getCode());
        }

        Branch saved = branches.saveAndFlush(branch);
        log.info("Branch {} created under company {} (id {})", saved.getCode(), company.getCode(), saved.getId());
        return OrganizationMapper.toResponse(saved);
    }

    @Transactional
    public BranchResponse updateBranch(Long companyId, Long branchId, UpdateBranchRequest request) {
        Branch branch = findBranch(companyId, branchId);
        branch.assertVersion(request.version());

        boolean activating = !branch.isActive() && request.active();
        boolean deactivating = branch.isActive() && !request.active();
        if (activating && !branch.getCompany().isActive()) {
            throw parentInactive("company", branch.getCompany().getCode());
        }
        if (deactivating && locations.existsByBranchIdAndActiveTrue(branchId)) {
            throw new BusinessException(OrganizationErrors.HAS_ACTIVE_CHILDREN,
                    "Deactivate all locations of branch " + branch.getCode() + " first",
                    Map.of("branchCode", branch.getCode()));
        }

        branch.rename(request.name());
        branch.updateDetails(request.ddaLicenseNo(), request.address(), request.phone());
        if (request.active()) branch.activate(); else branch.deactivate();

        return OrganizationMapper.toResponse(branches.saveAndFlush(branch));
    }

    // ===================================================================== locations

    public List<LocationResponse> listLocations(Long companyId, Long branchId) {
        findBranch(companyId, branchId);   // proves the branch belongs to this company
        return locations.findByBranchIdOrderByCodeAsc(branchId).stream().map(OrganizationMapper::toResponse).toList();
    }

    public LocationResponse getLocation(Long companyId, Long branchId, Long locationId) {
        findBranch(companyId, branchId);
        return OrganizationMapper.toResponse(findLocation(branchId, locationId));
    }

    @Transactional
    public LocationResponse createLocation(Long companyId, Long branchId, CreateLocationRequest request) {
        Branch branch = findBranch(companyId, branchId);
        if (!branch.isActive()) {
            throw parentInactive("branch", branch.getCode());
        }

        // The constructor refuses allowsSale on QUARANTINE / DISPOSAL / IN_TRANSIT (422 SALE_NOT_ALLOWED).
        Location location = new Location(branch, request.code(), request.name(), request.type(), request.allowsSale());

        if (locations.existsByBranchIdAndCode(branchId, location.getCode())) {
            throw duplicateCode("Location", location.getCode());
        }

        Location saved = locations.saveAndFlush(location);
        log.info("Location {} ({}) created in branch {} (id {})",
                saved.getCode(), saved.getType(), branch.getCode(), saved.getId());
        return OrganizationMapper.toResponse(saved);
    }

    @Transactional
    public LocationResponse updateLocation(Long companyId, Long branchId, Long locationId, UpdateLocationRequest request) {
        Branch branch = findBranch(companyId, branchId);
        Location location = findLocation(branchId, locationId);
        location.assertVersion(request.version());

        if (!request.active() && request.allowsSale()) {
            throw new BusinessException(OrganizationErrors.SALE_NOT_ALLOWED,
                    "An inactive location cannot allow sales", Map.of("locationCode", location.getCode()));
        }
        if (!location.isActive() && request.active() && !branch.isActive()) {
            throw parentInactive("branch", branch.getCode());
        }

        location.rename(request.name());
        if (request.active()) location.activate(); else location.deactivate();
        if (request.allowsSale()) location.allowSale(); else location.stopSale();   // allowSale() re-checks the type

        return OrganizationMapper.toResponse(locations.saveAndFlush(location));
    }

    // ===================================================================== helpers

    private Company findCompany(Long companyId) {
        return companies.findById(companyId)
                .orElseThrow(() -> BusinessException.notFound("Company", companyId));
    }

    /** Scoped: a branch of another company is "not found" (IDOR protection). */
    private Branch findBranch(Long companyId, Long branchId) {
        return branches.findByIdAndCompanyId(branchId, companyId)
                .orElseThrow(() -> BusinessException.notFound("Branch", branchId));
    }

    private Location findLocation(Long branchId, Long locationId) {
        return locations.findByIdAndBranchId(locationId, branchId)
                .orElseThrow(() -> BusinessException.notFound("Location", locationId));
    }

    private static BusinessException duplicateCode(String what, String code) {
        return new BusinessException(OrganizationErrors.DUPLICATE_CODE,
                what + " code " + code + " is already in use", Map.of("conflictingCode", code));
    }

    private static BusinessException parentInactive(String what, String code) {
        return new BusinessException(OrganizationErrors.PARENT_INACTIVE,
                "The " + what + " " + code + " is inactive", Map.of(what + "Code", code));
    }
}