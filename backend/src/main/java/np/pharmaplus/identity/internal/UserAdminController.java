package np.pharmaplus.identity.internal;

import np.pharmaplus.identity.api.PharmaUserPrincipal;
import np.pharmaplus.identity.api.UserDtos.UserDetail;
import np.pharmaplus.identity.api.UserDtos.UserSummary;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import jakarta.validation.Valid;
import np.pharmaplus.identity.api.UserDtos.CreateUserRequest;
import np.pharmaplus.identity.api.UserDtos.GrantRequest;
import np.pharmaplus.identity.api.UserDtos.GrantView;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import np.pharmaplus.identity.api.UserDtos.ResetPasswordRequest;
import np.pharmaplus.identity.api.UserDtos.UpdateProfileRequest;
import org.springframework.web.bind.annotation.PutMapping;

import java.net.URI;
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

    @PostMapping
    ResponseEntity<UserDetail> create(@AuthenticationPrincipal PharmaUserPrincipal actor,
                                      @Valid @RequestBody CreateUserRequest body) {
        UserDetail created = service.create(actor, body);
        return ResponseEntity.created(URI.create("/api/v1/users/" + created.user().id())).body(created);
    }

    @PostMapping("/{userId}/grants")
    ResponseEntity<GrantView> grant(@AuthenticationPrincipal PharmaUserPrincipal actor,
                                    @PathVariable("userId") Long userId, @Valid @RequestBody GrantRequest body) {
        return ResponseEntity.status(201).body(service.grant(actor, userId, body));
    }

    @PostMapping("/{userId}/grants/{grantId}/revoke")
    ResponseEntity<Void> revoke(@AuthenticationPrincipal PharmaUserPrincipal actor,
                                @PathVariable("userId") Long userId, @PathVariable("grantId") Long grantId) {
        service.revoke(actor, userId, grantId);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{userId}")
    UserDetail updateProfile(@AuthenticationPrincipal PharmaUserPrincipal actor, @PathVariable("userId") Long userId,
                             @Valid @RequestBody UpdateProfileRequest body) {
        return service.updateProfile(actor, userId, body);
    }

    @PostMapping("/{userId}/reset-password")
    ResponseEntity<Void> resetPassword(@AuthenticationPrincipal PharmaUserPrincipal actor,
                                       @PathVariable("userId") Long userId, @Valid @RequestBody ResetPasswordRequest body) {
        service.resetPassword(actor, userId, body.temporaryPassword());
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/unlock")
    ResponseEntity<Void> unlock(@AuthenticationPrincipal PharmaUserPrincipal actor, @PathVariable("userId") Long userId) {
        service.unlock(actor, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/deactivate")
    ResponseEntity<Void> deactivate(@AuthenticationPrincipal PharmaUserPrincipal actor, @PathVariable("userId") Long userId) {
        service.deactivate(actor, userId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{userId}/activate")
    ResponseEntity<Void> activate(@AuthenticationPrincipal PharmaUserPrincipal actor, @PathVariable("userId") Long userId) {
        service.activate(actor, userId);
        return ResponseEntity.noContent().build();
    }
}