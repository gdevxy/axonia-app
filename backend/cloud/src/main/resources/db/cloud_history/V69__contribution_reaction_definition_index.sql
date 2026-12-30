-- The placements of one custom reaction, reachable without reading every placement.
--
-- Two paths ask that question and neither had an index leading with definition_id. The vocabulary
-- administration page counts placements per definition on every load, and removing a definition
-- makes the ON DELETE CASCADE in V67 look for the rows it has to take down. Both were left scanning
-- contribution_reaction, which grows faster than anything else in the schema: a reaction is cheap to
-- place, and a member may place many on one contribution.
--
-- The existing indexes lead with organization_id and the contribution, which answers "what is on this
-- contribution" and cannot answer "where is this word used".
CREATE INDEX idx_contribution_reaction_definition ON public.contribution_reaction
    USING btree (definition_id);
