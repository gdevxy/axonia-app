-- A Community Hub's public card leaves organization for good: the contract half of V116.
--
-- V116 copied the six card columns into hub_card and kept them on organization, so the release serving during that
-- deploy kept the schema it expected. Every release since reads and writes the card in hub_card alone, so the
-- columns, their address index and the directory policy that reads organization.visibility go here.
--
-- hub_card is the authority wherever a card exists, and nothing is copied over one. The old columns only supply a
-- card for a hub that has none: a hub the release before V116 registered while V116 was being deployed.

-- Give up after five seconds rather than wait behind a long transaction: a waiting exclusive lock request holds up
-- every read of organization behind it, which is every request.
SET LOCAL lock_timeout = '5s';

-- Registry first, card second, the order registering and renaming a hub take them in. The card lock keeps joins and
-- leaves out while the members are counted: each writes its membership before its counter in one transaction, so
-- every count committed before this lock has its membership visible below, and every later one lands on top.
LOCK TABLE public.organization IN ACCESS EXCLUSIVE MODE;
LOCK TABLE public.hub_card IN SHARE ROW EXCLUSIVE MODE;

-- A hub without a card takes the one its old columns describe. Its public address may meanwhile belong to a hub
-- registered in hub_card, because the two address indexes never saw each other: the card that holds the address
-- keeps it, and the late hub takes the first free numbered one, the suggestion the application makes for a taken
-- address. A candidate is free when no card and no old column holds it, so two late hubs cannot be given the same.
INSERT INTO public.hub_card (organization_id, visibility, tagline, member_count, badge_key, accent_color,
                             public_address, created_at, updated_at)
SELECT o.id, o.visibility, o.tagline, o.member_count, o.badge_key, o.accent_color,
       CASE WHEN holder.organization_id IS NULL THEN o.public_address ELSE free.address END,
       o.created_at, o.updated_at
FROM public.organization o
LEFT JOIN public.hub_card holder ON holder.public_address = o.public_address
LEFT JOIN LATERAL (
    SELECT candidate.address
    FROM (SELECT suffix.n,
                 left(o.public_address, 119 - length(suffix.n::text)) || '-' || suffix.n::text AS address
          FROM generate_series(2, 2 + (SELECT count(*) FROM public.organization)::integer
                                    + (SELECT count(*) FROM public.hub_card)::integer) AS suffix(n)) candidate
    WHERE NOT EXISTS (SELECT 1 FROM public.hub_card taken WHERE taken.public_address = candidate.address)
      AND NOT EXISTS (SELECT 1 FROM public.organization taken WHERE taken.public_address = candidate.address)
    ORDER BY candidate.n
    LIMIT 1) free ON holder.organization_id IS NOT NULL
WHERE o.kind = 'HUB'
  AND NOT EXISTS (SELECT 1 FROM public.hub_card c WHERE c.organization_id = o.id);

-- A hub's member count is the number of people in its one community. The release before V116 bumped the counter on
-- the old column, without a timestamp to compare, so every card is counted again rather than reconciled. updated_at
-- stays: the application owns the clock, and a corrected tally is not an edit of the card.
UPDATE public.hub_card card
SET member_count = tally.members
FROM (SELECT c.organization_id, count(DISTINCT m.user_id) AS members
      FROM public.hub_card c
      LEFT JOIN public.memberships m ON m.organization_id = c.organization_id
      GROUP BY c.organization_id) tally
WHERE tally.organization_id = card.organization_id
  AND card.member_count <> tally.members;

-- The policy reads organization.visibility, so it goes before the column can. organization_public_hub_card_directory,
-- which reads the card, is the directory policy from here on, and a hub's visibility may now change on its card.
DROP POLICY organization_public_hub_directory ON public.organization;

DROP INDEX public.uq_organization_public_address;

ALTER TABLE public.organization
    DROP COLUMN visibility,
    DROP COLUMN tagline,
    DROP COLUMN member_count,
    DROP COLUMN badge_key,
    DROP COLUMN accent_color,
    DROP COLUMN public_address;
