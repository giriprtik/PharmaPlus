package np.pharmaplus.organization.internal;

import jakarta.validation.Valid;
import np.pharmaplus.organization.api.BranchDtos.BranchResponse;
import np.pharmaplus.organization.api.BranchDtos.CreateBranchRequest;
import np.pharmaplus.organization.api.BranchDtos.UpdateBranchRequest;
import np.pharmaplus.organization.api.CompanyDtos.CompanyResponse;
import np.pharmaplus.organization.api.CompanyDtos.CreateCompanyRequest;
import np.pharmaplus.organization.api.CompanyDtos.UpdateCompanyRequest;
import np.pharmaplus.organization.api.LocationDtos.CreateLocationRequest;
import np.pharmaplus.organization.api.LocationDtos.LocationResponse;
import np.pharmaplus.organization.api.LocationDtos.UpdateLocationRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.List;

/**
 * REST endpoints for company -> branch -> location  (~ an ASP.NET Core [ApiController]).
 *
 * Deliberately thin: HTTP in, HTTP out. No business logic, no repositories, no transactions,
 * no entities. Everything else is the service's job.
 *
 * ⚠️ No authentication yet (standards.md gap G1): local development only until Step 4.
 */
@RestController
@RequestMapping("/api/v1/companies")
class OrganizationController {

    private final OrganizationService service;

    OrganizationController(OrganizationService service) {
        this.service = service;
    }

    // ===================================================================== companies

    @GetMapping
    public List<CompanyResponse> listCompanies() {
        return service.listCompanies();
    }

    @GetMapping("/{companyId}")
    public CompanyResponse getCompany(@PathVariable("companyId") Long companyId) {
        return service.getCompany(companyId);
    }

    @PostMapping
    public ResponseEntity<CompanyResponse> createCompany(@Valid @RequestBody CreateCompanyRequest request) {
        CompanyResponse created = service.createCompany(request);
        return ResponseEntity.created(locationOf(created.id())).body(created);
    }

    @PutMapping("/{companyId}")
    public CompanyResponse updateCompany(@PathVariable("companyId") Long companyId,
                                         @Valid @RequestBody UpdateCompanyRequest request) {
        return service.updateCompany(companyId, request);
    }

    // ===================================================================== branches

    @GetMapping("/{companyId}/branches")
    public List<BranchResponse> listBranches(@PathVariable("companyId") Long companyId) {
        return service.listBranches(companyId);
    }

    @GetMapping("/{companyId}/branches/{branchId}")
    public BranchResponse getBranch(@PathVariable("companyId") Long companyId,
                                    @PathVariable("branchId") Long branchId) {
        return service.getBranch(companyId, branchId);
    }

    @PostMapping("/{companyId}/branches")
    public ResponseEntity<BranchResponse> createBranch(@PathVariable("companyId") Long companyId,
                                                       @Valid @RequestBody CreateBranchRequest request) {
        BranchResponse created = service.createBranch(companyId, request);
        return ResponseEntity.created(locationOf(created.id())).body(created);
    }

    @PutMapping("/{companyId}/branches/{branchId}")
    public BranchResponse updateBranch(@PathVariable("companyId") Long companyId,
                                       @PathVariable("branchId") Long branchId,
                                       @Valid @RequestBody UpdateBranchRequest request) {
        return service.updateBranch(companyId, branchId, request);
    }

    // ===================================================================== locations

    @GetMapping("/{companyId}/branches/{branchId}/locations")
    public List<LocationResponse> listLocations(@PathVariable("companyId") Long companyId,
                                                @PathVariable("branchId") Long branchId) {
        return service.listLocations(companyId, branchId);
    }

    @GetMapping("/{companyId}/branches/{branchId}/locations/{locationId}")
    public LocationResponse getLocation(@PathVariable("companyId") Long companyId,
                                        @PathVariable("branchId") Long branchId,
                                        @PathVariable("locationId") Long locationId) {
        return service.getLocation(companyId, branchId, locationId);
    }

    @PostMapping("/{companyId}/branches/{branchId}/locations")
    public ResponseEntity<LocationResponse> createLocation(@PathVariable("companyId") Long companyId,
                                                           @PathVariable("branchId") Long branchId,
                                                           @Valid @RequestBody CreateLocationRequest request) {
        LocationResponse created = service.createLocation(companyId, branchId, request);
        return ResponseEntity.created(locationOf(created.id())).body(created);
    }

    @PutMapping("/{companyId}/branches/{branchId}/locations/{locationId}")
    public LocationResponse updateLocation(@PathVariable("companyId") Long companyId,
                                           @PathVariable("branchId") Long branchId,
                                           @PathVariable("locationId") Long locationId,
                                           @Valid @RequestBody UpdateLocationRequest request) {
        return service.updateLocation(companyId, branchId, locationId, request);
    }

    // ===================================================================== helpers

    /** Location header for 201 Created: the URL of the new resource (current URL + /{id}). */
    private static URI locationOf(Long id) {
        return ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(id).toUri();
    }
}