-- V5 made the tag vocabulary community-scoped and, having no record of which community an old org-wide row had been
-- written for, handed a copy of it to every community that had signalled EITHER of the tags it names. That was too
-- generous. A community that only ever signalled the canonical inherited an alias for a variant it has never used, and
-- a community that only ever signalled one half of a dismissed pair inherited a verdict about a tag it has never used.
-- Those rows do not describe the vocabulary of the community that holds them; they are the shadow of another one's.
--
-- Nothing can ever resolve through such an alias: resolution keys on the variant, and no signal here carries it. The
-- curation card draws its variant chips from the community's raw signal tags, so the row draws no chip, and there is no
-- click that splits it off. It is not inert, either: mergeMany reads the whole alias map when it looks for cycles, so
-- the invisible row can answer ALIAS_CYCLE, "already used as a canonical tag", to a merge the curator has no way to
-- unblock.
--
-- The dismissals go with them, for the same reason. A dismissal is a curator's verdict that two names in front of them
-- mean different things; a pair naming a tag the community has never signalled is a verdict it was never in a position
-- to reach. Today it is silent rather than obstructive, since a suggestion is only ever drawn between two names the
-- community can see and the pair matches none of them. It does not stay silent: the day that name does enter the
-- vocabulary, carried in by new content or by a rename onto it, the pair suppresses a merge suggestion this curator
-- never dismissed, and no endpoint lists dismissals, so nothing can show them why the suggestion never came. Every
-- write path already holds the invariant restored here: dismiss and undismiss refuse tags outside the community's
-- vocabulary, and rename and delete retire the rows naming a name that stops existing.
--
-- A name is the community's when its own signals carry it, or when it is the canonical its surviving aliases fold into:
-- a canonical outlives the last signal spelled that way, and the curation card still shows it. Both tags of a dismissal
-- must be the community's, or the pair is not about this community.

DELETE FROM public.expertise_tag_alias a
 WHERE NOT EXISTS (SELECT 1
                     FROM public.expertise_signal s
                    WHERE s.organization_id = a.organization_id
                      AND s.community_id = a.community_id
                      AND s.tag = a.variant_tag);

WITH community_name AS (
    SELECT s.organization_id, s.community_id, s.tag AS name
      FROM public.expertise_signal s
     UNION
    SELECT a.organization_id, a.community_id, a.canonical_tag
      FROM public.expertise_tag_alias a
)
DELETE FROM public.expertise_tag_dismissal d
 WHERE NOT EXISTS (SELECT 1
                     FROM community_name n
                    WHERE n.organization_id = d.organization_id
                      AND n.community_id = d.community_id
                      AND n.name = d.tag_low)
    OR NOT EXISTS (SELECT 1
                     FROM community_name n
                    WHERE n.organization_id = d.organization_id
                      AND n.community_id = d.community_id
                      AND n.name = d.tag_high);
