package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.UserDtos.UserDetail;
import np.pharmaplus.identity.api.UserDtos.UserSummary;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/users")
class UserAdminController {

    private final UserAdminService service;

    UserAdminController(UserAdminService service) {
        this.service = service;
    }

    @GetMapping
    List<UserSummary> list(@AuthenticationPrincipal PharmaUserPrincipal reader) {
        return service.listVisible(reader);
    }

    @GetMapping("/{userId}")
    UserDetail get(@AuthenticationPrincipal PharmaUserPrincipal reader, @PathVariable("userId") Long userId) {
        return service.get(reader, userId);
    }
}