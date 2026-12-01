package com.hotelhub.common;

public final class Roles {

    public static final String CUSTOMER = "Customer";
    public static final String RECEPTION = "Reception";
    public static final String EVENT_COORDINATOR = "Event Coordinator";
    public static final String FINANCE = "Finance";
    public static final String MANAGER = "Manager";
    public static final String ADMINISTRATOR = "Administrator";

    public static final String AUTH_RECEPTION = "hasAnyAuthority('ROLE_Reception','ROLE_Manager','ROLE_Administrator')";
    public static final String AUTH_EVENTS = "hasAnyAuthority('ROLE_Event Coordinator','ROLE_Manager','ROLE_Administrator')";
    public static final String AUTH_FINANCE = "hasAnyAuthority('ROLE_Finance','ROLE_Manager','ROLE_Administrator')";
    public static final String AUTH_REPORTS = "hasAnyAuthority('ROLE_Manager','ROLE_Administrator','ROLE_Finance')";
    public static final String AUTH_ADMIN = "hasAuthority('ROLE_Administrator')";
    public static final String AUTH_POLICY = "hasAnyAuthority('ROLE_Manager','ROLE_Administrator')";
    public static final String AUTH_STAFF = "hasAnyAuthority('ROLE_Reception','ROLE_Event Coordinator','ROLE_Finance','ROLE_Manager','ROLE_Administrator')";

    private Roles() {
    }
}
