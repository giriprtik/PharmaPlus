package np.pharmaplus.platform.internal;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import np.pharmaplus.platform.api.AuditDtos.AuditPage;
import np.pharmaplus.shared.audit.AuditAction;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

@RestController
@RequestMapping("/api/v1/audit")
class AuditController {

    private final AuditQueryService audit;

    AuditController(AuditQueryService audit) {
        this.audit = audit;
    }

    /** Newest first. Without from/to: the last 30 days. action is an enum, so the API docs list every value. */
    @GetMapping
    AuditPage search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) AuditAction action,
            @RequestParam(required = false) Long actorId,
            @RequestParam(required = false) @Size(max = 60) String entityType,
            @RequestParam(required = false) @Size(max = 64) String entityId,
            @RequestParam(defaultValue = "0") @Min(0) @Max(10_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(AuditQueryService.MAX_SIZE) int size) {
        return audit.search(new AuditQueryService.Filter(from, to, action, actorId, entityType, entityId), page, size);
    }
}