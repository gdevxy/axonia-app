-- Proof that a member filed a report, and nothing else. It holds no summary, no detail and no address: the transport
-- owns delivery once it accepts the message, so there is no retry to hold a body for, and storing free text authored
-- by one member that can name others would be personal data kept to serve a retry that never runs.
--
-- `reference` is UNIQUE rather than merely indexed: references are minted at random and never read-before-insert, so
-- the constraint is what makes two concurrent submits unable to both claim the same code.
--
-- `filed_by_subject_id` names an axonia operator on an impersonated submit, not the member. It is RETAIN in the
-- footprint for the same reason organization.closed_by is: it is personal data belonging to nobody's data-subject
-- request, so no erasure touches it and no export carries it.
CREATE TABLE public.support_report_receipt (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    reference character varying(16) NOT NULL UNIQUE,
    subject_id character varying(255) NOT NULL,
    organization_id character varying(255) NOT NULL,
    category character varying(32) NOT NULL,
    blocking character varying(32),
    delivery character varying(16) NOT NULL,
    filed_by_subject_id character varying(255),
    created_at timestamp with time zone NOT NULL
);

CREATE INDEX support_report_receipt_organization_idx
    ON public.support_report_receipt (organization_id, created_at DESC);

ALTER TABLE public.support_report_receipt ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.support_report_receipt
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

GRANT SELECT ON public.support_report_receipt TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.support_report_receipt FOR SELECT TO axonia_backoffice_read USING (true);
