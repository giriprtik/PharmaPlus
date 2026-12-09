package np.pharmaplus.catalog.api;

/** Only on MEDICINE; anything but NONE also requires a prescription. */
public enum ControlledClass { NONE, PSYCHOTROPIC, NARCOTIC }