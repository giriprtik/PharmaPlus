package np.pharmaplus.identity.api;

/** Used by sales (Step 11) right before performing an action that needed an override. */
public interface OverrideApprovals {

    /**
     * Uses up a one-time approval. True exactly once, and only if the token matches this action, target,
     * location and requesting cashier, and hasn't expired. Every other case: false (never throws for a bad token).
     */
    boolean consume(String token, OverrideAction action, String targetRef, long locationId, long requestedByUserId);
}