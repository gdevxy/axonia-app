-- One spelling of a tag, everywhere it is stored.
--
-- The three content stores each used to keep a tag the way its writer happened to clean it: the library lowercased,
-- the events context preserved the caller's case, and only the expertise projection slugified. The curation vocabulary
-- is read off the projection, so a curator's rename or delete always named the slug and compared it to a spelling no
-- content store held: usage reported nothing, a delete wiped the projection while leaving the content tagged, and the
-- tag came back on the next edit. Every multi-word, accented or capitalized tag was affected.
--
-- tag_slug mirrors dev.axonia.TagNormalizer step for step: lowercase, NFD-decompose, drop the non-ASCII (the accent
-- marks NFD just split off), collapse every run of non-alphanumerics into one "-", trim the "-" off both ends. It is a
-- migration-local tool and is dropped again at the end.

CREATE FUNCTION public.tag_slug(raw text) RETURNS text
    LANGUAGE sql IMMUTABLE STRICT
    AS $$
        SELECT btrim(
                   regexp_replace(
                       regexp_replace(normalize(lower(raw), NFD), '[^[:ascii:]]', '', 'g'),
                       '[^a-z0-9]+', '-', 'g'),
                   '-')
    $$;

-- The artifacts whose tag list this migration is about to change, captured before it changes: a re-spelled tag, a tag
-- that slugifies to nothing and is dropped, or two spellings folding into one. Each needs its search_document, the
-- denormalized text search_vector is generated from, recomposed afterwards.
CREATE TEMPORARY TABLE retagged_artifact AS
SELECT artifact_id
  FROM public.artifact_tag
 GROUP BY artifact_id
HAVING count(*) FILTER (WHERE tag <> public.tag_slug(tag) OR public.tag_slug(tag) = '') > 0
    OR count(DISTINCT public.tag_slug(tag)) <> count(*);

-- A tag with no alphanumerics left is not a subject, it is punctuation. It is dropped rather than stored blank.
DELETE FROM public.artifact_tag WHERE public.tag_slug(tag) = '';
DELETE FROM public.topic_tag WHERE public.tag_slug(tag) = '';
DELETE FROM public.event_slot_tag WHERE public.tag_slug(tag) = '';

-- Two spellings of one tag on the same record fold into one, lowest ctid surviving. This has to happen before the
-- rewrite: topic_tag and event_slot_tag would reject the collision on their composite primary key, and artifact_tag,
-- which has none, would silently keep the record tagged twice.
DELETE FROM public.artifact_tag a
 USING public.artifact_tag b
 WHERE a.artifact_id = b.artifact_id
   AND public.tag_slug(a.tag) = public.tag_slug(b.tag)
   AND a.ctid > b.ctid;

DELETE FROM public.topic_tag a
 USING public.topic_tag b
 WHERE a.topic_id = b.topic_id
   AND public.tag_slug(a.tag) = public.tag_slug(b.tag)
   AND a.ctid > b.ctid;

DELETE FROM public.event_slot_tag a
 USING public.event_slot_tag b
 WHERE a.slot_id = b.slot_id
   AND public.tag_slug(a.tag) = public.tag_slug(b.tag)
   AND a.ctid > b.ctid;

UPDATE public.artifact_tag SET tag = public.tag_slug(tag) WHERE tag <> public.tag_slug(tag);
UPDATE public.topic_tag SET tag = public.tag_slug(tag) WHERE tag <> public.tag_slug(tag);
UPDATE public.event_slot_tag SET tag = public.tag_slug(tag) WHERE tag <> public.tag_slug(tag);

-- Composed exactly as ArtifactService and ArtifactTagWriter.REFRESH_DOCUMENT_SQL compose it: title, description, tags,
-- single-spaced and trimmed. The three must agree, or a curated artifact stops matching its own free-text search.
UPDATE public.artifact a
   SET search_document = btrim(a.title || ' ' || a.description || ' '
           || coalesce((SELECT string_agg(t.tag, ' ' ORDER BY t.tag)
                          FROM public.artifact_tag t
                         WHERE t.artifact_id = a.id), ''))
 WHERE a.id IN (SELECT artifact_id FROM retagged_artifact);

DROP TABLE retagged_artifact;
DROP FUNCTION public.tag_slug(text);
