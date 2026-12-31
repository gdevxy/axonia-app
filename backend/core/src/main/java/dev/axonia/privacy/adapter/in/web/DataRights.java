package dev.axonia.privacy.adapter.in.web;

/** What the caller may do about their own data, with the Organization of their token taken into account. */
record DataRights(boolean ownsAccount, boolean canExport) {
}
