package np.pharmaplus.identity.internal;

import jakarta.validation.Valid;
import np.pharmaplus.identity.api.OverrideDtos.OverrideRequest;
import np.pharmaplus.identity.api.OverrideDtos.OverrideResponse;
import np.pharmaplus.identity.api.PharmaUserPrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/overrides")
class OverrideController {

    private final OverrideService service;

    OverrideController(OverrideService service) {
        this.service = service;
    }

    /** Called by the cashier's POS with the supervisor's credentials. The cashier's session is untouched. */
    @PostMapping
    ResponseEntity<OverrideResponse> approve(@AuthenticationPrincipal PharmaUserPrincipal cashier,
                                             @Valid @RequestBody OverrideRequest body) {
        return ResponseEntity.status(201).body(service.approve(cashier, body));
    }
}