-- A Community Hub's public card gains a table of the hub module's own: the expand half of a two-deploy move.
--
-- visibility, tagline, member_count, badge_key, accent_color and public_address describe a hub's card in the
-- public directory, and nothing but the hub module reads them. They sat on organization, so every enterprise row
-- carried a PRIVATE visibility and a member count nobody bumped. hub_card holds them for the hubs alone, one row
-- per hub, and the release that ships this migration reads and writes the card there alone.
--
-- Expand only: the six columns, their index and the old directory policy stay on organization, so the instance
-- still serving during the deploy keeps working and a rollback finds the schema it expects. A later migration,
-- shipped in a later deploy, backfills any hub the old instance created meanwhile and drops them.
-- No per-table GRANT for axonia_app: the baseline's ALTER DEFAULT PRIVILEGES covers it.
CREATE TABLE public.hub_card (
    organization_id character varying(255) NOT NULL,
    visibility character varying(20) NOT NULL,
    tagline character varying(160),
    member_count bigint NOT NULL,
    badge_key character varying(512),
    accent_color character varying(7),
    public_address character varying(120),
    created_at timestamp with time zone NOT NULL,
    updated_at timestamp with time zone NOT NULL
);

ALTER TABLE ONLY public.hub_card
    ADD CONSTRAINT hub_card_pkey PRIMARY KEY (organization_id);

-- The card goes with its Organization: deleting a hub's registry row is the last step of deleting the hub.
ALTER TABLE ONLY public.hub_card
    ADD CONSTRAINT fk_hub_card_organization FOREIGN KEY (organization_id)
        REFERENCES public.organization(id) ON DELETE CASCADE;

CREATE UNIQUE INDEX uq_hub_card_public_address ON public.hub_card USING btree (public_address)
    WHERE (public_address IS NOT NULL);

INSERT INTO public.hub_card (organization_id, visibility, tagline, member_count, badge_key, accent_color,
                             public_address, created_at, updated_at)
SELECT id, visibility, tagline, member_count, badge_key, accent_color, public_address, created_at, updated_at
FROM public.organization
WHERE kind = 'HUB';

ALTER TABLE public.hub_card ENABLE ROW LEVEL SECURITY;

CREATE POLICY organization_isolation ON public.hub_card
    USING (((organization_id)::text = current_setting('app.current_org'::text, true)))
    WITH CHECK (((organization_id)::text = current_setting('app.current_org'::text, true)));

-- The anonymous public directory, the one sanctioned cross-tenant read, as organization_public_hub_directory was.
CREATE POLICY hub_card_public_directory ON public.hub_card FOR SELECT
    USING (((visibility)::text = 'PUBLIC'::text));

-- The back office read the moved columns off organization, and still reads them here.
GRANT SELECT ON public.hub_card TO axonia_backoffice_read;
CREATE POLICY backoffice_read ON public.hub_card FOR SELECT TO axonia_backoffice_read USING (true);

-- A public hub's registry row stays readable from any scope, so its directory card can carry its name, now read
-- from the card. Scoped TO axonia_app, the one role that serves the directory: a policy's sub-select runs with the
-- privileges of whoever queries the table, and the tenant-discovery role holds no grant on hub_card, so a policy
-- applying to every role would refuse its every read of organization. The two cross-tenant read roles see every row
-- through their own policies already. organization_public_hub_directory, which reads the old column, stays beside it
-- until the contract half drops that column.
CREATE POLICY organization_public_hub_card_directory ON public.organization FOR SELECT TO axonia_app
    USING ((((kind)::text = 'HUB'::text) AND EXISTS (
        SELECT 1 FROM public.hub_card card
        WHERE card.organization_id = organization.id AND (card.visibility)::text = 'PUBLIC'::text)));

-- The new release registers an Organization without the card columns, so the two NOT NULL ones need a default.
ALTER TABLE public.organization
    ALTER COLUMN visibility SET DEFAULT 'PRIVATE',
    ALTER COLUMN member_count SET DEFAULT 0;
