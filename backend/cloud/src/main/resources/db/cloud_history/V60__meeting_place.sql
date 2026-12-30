--- A room is three facts, not one: where the session physically is, the link that opens it, and
--- whatever a guest needs to get in (a meeting ID, a passcode, a dial-in). 0058 modelled only the
--- link, and validated it as an address, so a community that meets in a building could not say so.
---
--- meeting_url is RENAMED rather than kept beside a new column: every stored value is already a
--- join link, because ValidMeetingUrl has refused anything else since 0058, so the rename needs no
--- data migration and leaves no column behind whose meaning a later reader has to guess.
---
--- All three stay nullable on both tables, for the reason V58 gave: the feed and the join control
--- branch on whether a part exists, and "absent" must not collide with "the empty string".

ALTER TABLE public.event_series
    RENAME COLUMN meeting_url TO join_url;

ALTER TABLE public.event_series
    ADD COLUMN location character varying(512),
    ADD COLUMN joining_details character varying(2048);

ALTER TABLE public.community_session
    RENAME COLUMN meeting_url TO join_url;

ALTER TABLE public.community_session
    ADD COLUMN location character varying(512),
    ADD COLUMN joining_details character varying(2048);
