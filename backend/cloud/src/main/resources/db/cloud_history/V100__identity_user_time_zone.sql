-- Where a member sits in time. observed_time_zone is what their browser reported; declared_time_zone is
-- what they set by hand, and it wins wherever both are present. The mirror keeps refreshing underneath
-- the declaration, so clearing one lands on a current reading rather than a stale one - the arrangement
-- V56 gave the avatar, for the same reason.
--
-- Both nullable, and deliberately not backfilled. A member nobody has observed and who has declared
-- nothing has no clock, and every read says so: defaulting to UTC would seat every unmeasured member in
-- London, and a reader could not tell that from a measurement.
ALTER TABLE identity_user
    ADD COLUMN observed_time_zone character varying(64),
    ADD COLUMN declared_time_zone character varying(64);
