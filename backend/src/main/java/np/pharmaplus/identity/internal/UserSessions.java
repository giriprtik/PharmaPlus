package np.pharmaplus.identity.internal;

import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;
import org.springframework.stereotype.Component;

import java.util.Objects;
import java.util.Set;

/**
 * Ends a user's sessions in SQL Server. Spring Session indexes every logged-in session by principal name (username).
 * Used now by change-password; later by deactivation, role changes and admin password reset (F34).
 */
@Component
class UserSessions {

    private final FindByIndexNameSessionRepository<? extends Session> sessions;

    UserSessions(FindByIndexNameSessionRepository<? extends Session> sessions) {
        this.sessions = sessions;
    }

    /** @return how many sessions were ended */
    int endOtherSessions(String username, String keepSessionId) {
        Set<String> ids = Set.copyOf(sessions.findByPrincipalName(username).keySet());
        int ended = 0;
        for (String id : ids) {
            if (!Objects.equals(id, keepSessionId)) {
                sessions.deleteById(id);
                ended++;
            }
        }
        return ended;
    }

    int endAllSessions(String username) {
        return endOtherSessions(username, null);
    }
}