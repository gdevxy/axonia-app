package dev.axonia.hub.application;

/**
 * What the settings of the current company start from. {@code loginConnected} is about connections alone, and
 * {@code companyLogin} about a directory in use as well.
 */
public record CompanyState(boolean openedByPerson, boolean inviteLinks, boolean companyLogin, boolean loginConnected) {
}
