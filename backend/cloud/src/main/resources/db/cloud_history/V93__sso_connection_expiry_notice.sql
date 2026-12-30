-- Which expiry warning has already been sent for this connection's current credential
-- (credential lifecycle, slice 5: docs/superpowers/specs/2026-09-06-sso-credential-lifecycle-design.md).
--
-- Two warnings, at 30 days and at 7, and then silence. A daily tick with no memory would send the same
-- warning every morning for a month, which trains an administrator to filter it exactly when it starts
-- mattering.
--
-- It holds the threshold rather than a timestamp because the threshold is what the decision is made on:
-- "has the 30 day warning gone out" is directly readable, where a timestamp would have to be re-derived
-- against the expiry date every tick and would answer differently if that date changed underneath it.
--
-- Cleared whenever the expiry changes, which is what re-arms both warnings after a rotation. That is the
-- same moment slice 4 resets oidc_secret_expiry to UNKNOWN when a secret is replaced without a restated
-- date, so the two facts about a rotation are handled together.
--
-- Nullable, and null means no warning has been sent for the credential currently on this row.

ALTER TABLE public.sso_connection
    ADD COLUMN expiry_warned_threshold_days smallint;
