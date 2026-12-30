ALTER TABLE public.communities
    ADD COLUMN can_manage_communication      boolean NOT NULL DEFAULT false,
    ADD COLUMN notify_session_upcoming       boolean NOT NULL DEFAULT true,
    ADD COLUMN notify_session_wrap_up        boolean NOT NULL DEFAULT true,
    ADD COLUMN session_upcoming_lead_days    integer NOT NULL DEFAULT 3,
    ADD COLUMN wrap_up_grace_hours           integer NOT NULL DEFAULT 48;

ALTER TABLE public.communities
    ADD CONSTRAINT communities_lead_days_sane   CHECK (session_upcoming_lead_days BETWEEN 0 AND 30),
    ADD CONSTRAINT communities_grace_hours_sane CHECK (wrap_up_grace_hours BETWEEN 0 AND 336);
