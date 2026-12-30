--- The first row axonia has ever stored about a person who may belong to no Organization at all.
--- Isolated by app.current_subject rather than app.current_org: the payer here is a person, and a
--- person is not a tenant. See docs/superpowers/specs/2026-08-18-the-axonian-a-standing-that-travels-design.md
---
--- The read policy is permissive on purpose, in the shape personal_access_token already uses for its
--- authentication lookup. The ring has to resolve for a list of forty people rendering an attendee
--- list, so "does this person hold a standing" must be answerable by anybody who can see the person.
--- That is safe only because this row holds nothing but a subject, a ring name and two dates: what a
--- person PAID lives in standing_charge, which is subject-scoped for reads as well as writes.
---
--- No organization_id, deliberately. A standing outlives any one hub, so closing an Organization must
--- never reach it, which is also why this module implements no OrganizationDataPurger.

CREATE TABLE public.standing (
    subject character varying(255) NOT NULL,
    ring character varying(64) NOT NULL,
    paid_through date NOT NULL,
    renewing boolean NOT NULL,
    currency character varying(3) NOT NULL,
    started_at timestamp with time zone NOT NULL,
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.standing
    ADD CONSTRAINT standing_pkey PRIMARY KEY (subject);

CREATE INDEX idx_standing_renewal ON public.standing USING btree (renewing, paid_through);

ALTER TABLE public.standing ENABLE ROW LEVEL SECURITY;

CREATE POLICY standing_public_read ON public.standing FOR SELECT USING (true);

CREATE POLICY standing_subject_write ON public.standing
    USING (((subject)::text = current_setting('app.current_subject'::text, true)))
    WITH CHECK (((subject)::text = current_setting('app.current_subject'::text, true)));
