-- The anonymous proof that an erasure ran. It names nobody: no subject, no display name, no email, only the
-- unlinkable surrogate its surviving rows now carry. That is why it needs no retention policy of its own, and why
-- "did you erase me?" cannot be answered by lookup - the honest answer is that we hold nothing about that person,
-- which is the same answer.
--
-- It cannot live in backoffice_audit_event: that table is REVOKEd from axonia_app, and a self-service erasure has no
-- operator behind it. So it is a product table with the standard organization_isolation policy, plus a back-office
-- read policy so the vendor can read every receipt cross-Organization for accountability.
CREATE TABLE public.erasure_receipt (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    organization_id character varying(255) NOT NULL,
    surrogate_id character varying(255) NOT NULL,
    erased_at timestamp with time zone NOT NULL,
    deleted_row_count bigint NOT NULL,
    cleared_row_count bigint NOT NULL,
    anonymised_row_count bigint NOT NULL,
    media_residue bigint NOT NULL
);

CREATE INDEX erasure_receipt_organization_idx ON public.erasure_receipt (organization_id, erased_at DESC);

ALTER TABLE public.erasure_receipt ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.erasure_receipt
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.erasure_receipt TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.erasure_receipt FOR SELECT TO axonia_backoffice_read USING (true);
