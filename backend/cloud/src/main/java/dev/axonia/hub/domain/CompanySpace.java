package dev.axonia.hub.domain;

/**
 * How a company came into being, and whether a link lets people in. Nothing is stored about one the operator
 * provisioned until its Owner switches the links on.
 */
public record CompanySpace(boolean openedByPerson, boolean inviteLinks) {

    public static final CompanySpace OPENED_BY_A_PERSON = new CompanySpace(true, true);

    public static final CompanySpace PROVISIONED = new CompanySpace(false, false);
}
