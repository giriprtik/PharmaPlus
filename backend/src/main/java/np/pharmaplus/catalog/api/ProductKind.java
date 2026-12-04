package np.pharmaplus.catalog.api;

/** ADR-020 C2. Stored by name (ck_product_kind): never rename. */
public enum ProductKind {
    MEDICINE, SUPPLEMENT, MEDICAL_DEVICE, MEDICAL_SUPPLY, PERSONAL_CARE, COSMETIC, BABY_CARE, GENERAL;

    /** Composition and dosage form make sense only for these. */
    public boolean hasComposition() { return this == MEDICINE || this == SUPPLEMENT; }
}