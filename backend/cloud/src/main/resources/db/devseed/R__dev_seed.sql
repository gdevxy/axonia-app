-- DEV-profile-only seed (see spring.flyway.locations in application-DEV.properties).
-- Keyed to the pinned subject UUIDs committed in backend/keycloak/axonia-dev-realm.json:
--   alice 1111… (organizer), bob 2222…, carol 3333… (members, organization default),
--   dave 4444… (organization acme — exercises the Organization seam, deliberately no data here).
-- Repeatable migration, idempotent: ON CONFLICT / NOT EXISTS guards allow re-runs.

-- Organization registry. The baseline seeds no Organization (ADR-0011): production starts empty and
-- every Organization is created deliberately. DEV recreates the two the local realm expects, so
-- alice/bob/carol resolve in 'default' and dave exercises the Organization seam from 'acme'.
INSERT INTO organization (id, name, kind, created_at, updated_at) VALUES
    ('default', 'Default', 'ENTERPRISE', now(), now()),
    ('acme', 'Acme Corp', 'ENTERPRISE', now(), now())
ON CONFLICT (id) DO NOTHING;

-- The domains seed-org-memberships.sh gives the two Organizations at Keycloak, which keeps proven ones only.
INSERT INTO sso_email_domain_claim (organization_id, domain, token, verified_at, proof_method, created_at, updated_at, version) VALUES
    ('default', 'axonia.dev', 'dev-seed-axonia-dev', now(), 'DNS_TXT', now(), now(), 0),
    ('acme', 'acme.dev', 'dev-seed-acme-dev', now(), 'DNS_TXT', now(), now(), 0)
ON CONFLICT DO NOTHING;

-- 'default' access. Ids are pinned so role_permission/role_binding can reference them from a
-- repeatable migration; the sequence is realigned afterwards so runtime inserts do not collide.
INSERT INTO role (id, organization_id, name, description, system, slug, created_at, updated_at, version) VALUES
    (1, 'default', 'Owner', 'Full control of the organization, including deletion and ownership transfer.', true, 'owner', now(), now(), 0),
    (2, 'default', 'Admin', 'Manage members, roles, single sign-on, directory sync, and catalog.', true, 'admin', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO role_permission (role_id, permission) VALUES
    (1, 'organization:write'), (1, 'organization:delete'), (1, 'ownership:transfer'),
    (1, 'member:read'), (1, 'member:write'),
    (1, 'role:read'), (1, 'role:assign'), (1, 'role:write'),
    (1, 'sso:read'), (1, 'sso:write'),
    (1, 'scim:read'), (1, 'scim:write'),
    (1, 'community_kind:read'), (1, 'community_kind:write'),
    (1, 'library_type:read'), (1, 'library_type:write'),
    (1, 'section_type:read'), (1, 'section_type:write'),
    (1, 'community:create'), (1, 'organization:export'),
    (1, 'communication:write'),
    (1, 'reaction:read'), (1, 'reaction:write'), (1, 'health:read'), (1, 'invite:write'),
    (2, 'organization:write'),
    (2, 'member:read'), (2, 'member:write'),
    (2, 'role:read'), (2, 'role:assign'), (2, 'role:write'),
    (2, 'sso:read'), (2, 'sso:write'),
    (2, 'scim:read'), (2, 'scim:write'),
    (2, 'community_kind:read'), (2, 'community_kind:write'),
    (2, 'library_type:read'), (2, 'library_type:write'),
    (2, 'section_type:read'), (2, 'section_type:write'),
    (2, 'community:create')
ON CONFLICT DO NOTHING;

-- alice owns 'default' in person: a group counts only when an Organization's own connection asserts it.
DELETE FROM role_binding WHERE organization_id = 'default' AND subject_type = 'GROUP' AND subject_id = 'axonia-org-admins';

INSERT INTO role_binding (id, organization_id, subject_type, subject_id, role_id, subject_label, created_at, updated_at, version) VALUES
    (1, 'default', 'USER', '11111111-1111-1111-1111-111111111111', 1, 'Alice Anderson', now(), now(), 0)
ON CONFLICT DO NOTHING;

SELECT setval('role_id_seq', (SELECT coalesce(max(id), 0) + 1 FROM role), false);
SELECT setval('role_assignment_id_seq', (SELECT coalesce(max(id), 0) + 1 FROM role_binding), false);

-- 'default' reference catalogs. These start from the Java-side *Defaults services
-- (CommunityKindDefaults / ArtifactTypeDefaults / SectionTypeDefaults) and then curate, which is
-- precisely what ADR-0005 says an Organization does: the default set is "a starting point, not a
-- fixed set". 'Guild' is 'default' own curated addition, so DEV exercises a vocabulary that has grown
-- past its seed rather than a pristine one no real Organization would still have.
-- Ids are pinned and contiguous; the old baseline's gaps were residue of rows deleted before the
-- pg_dump and carry no meaning.
INSERT INTO community_kind (id, organization_id, label, created_at, updated_at, version) VALUES
    (1, 'default', 'Community of Practice', now(), now(), 0),
    (2, 'default', 'Guild', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO artifact_type (id, organization_id, label, icon, accent_color, created_at, updated_at, version) VALUES
    (1, 'default', 'ADR', 'file-check', '#6e3ceb', now(), now(), 0),
    (2, 'default', 'Article', 'newspaper', '#1aa6a0', now(), now(), 0),
    (3, 'default', 'Notes', 'notebook-pen', '#3b82de', now(), now(), 0),
    (4, 'default', 'Recording', 'circle-play', '#f2603c', now(), now(), 0),
    (5, 'default', 'Repo', 'git-branch', '#1f9d63', now(), now(), 0),
    (6, 'default', 'Slides', 'presentation', '#d9871f', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

INSERT INTO event_section_type (id, organization_id, label, expects_presenter, icon, accent_color, created_at, updated_at, version) VALUES
    (1, 'default', 'Ice Breaker', false, 'snowflake', '#3b82de', now(), now(), 0),
    (2, 'default', 'Lightning Talk', true, 'zap', '#d9871f', now(), now(), 0),
    (3, 'default', 'Deep Dive', true, 'telescope', '#6e3ceb', now(), now(), 0),
    (4, 'default', 'Round Table', false, 'messages-square', '#1f9d63', now(), now(), 0),
    (5, 'default', 'Q&A', false, 'help-circle', '#3b82de', now(), now(), 0)
ON CONFLICT (id) DO NOTHING;

SELECT setval('community_kind_id_seq', (SELECT coalesce(max(id), 0) + 1 FROM community_kind), false);
SELECT setval('artifact_type_id_seq', (SELECT coalesce(max(id), 0) + 1 FROM artifact_type), false);
SELECT setval('event_section_type_id_seq', (SELECT coalesce(max(id), 0) + 1 FROM event_section_type), false);

-- IdP-asserted profiles. alice (organizer / Tenant Owner) is seeded directly so she can
-- mint a SCIM token, and dave anchors the second organization. bob and carol are intentionally
-- NOT seeded here: they are provisioned over the REAL SCIM endpoint by
-- `backend/keycloak/seed-scim-org-units.sh`, which also stamps their org-unit labels so
-- cross-team reach has data. Seeding them here would make the SCIM POST 409 on email, and
-- their names/units appear once that script runs (sub-less) and they first enter an
-- Organization (sub attaches by email).
--
-- Until then the memberships below name a subject no identity_user row carries, and the
-- community roster renders them as "Deleted member": UserService.resolve is total, so an
-- id matching no row comes back ERASED under that neutral label rather than being dropped.
-- Nothing is broken, the sub simply has not attached yet. attachSub runs off the `org`
-- claim, which a token carries only once the login asked for `organization:<alias>`, so a
-- session left sitting in the lobby attaches nothing. Their Keycloak ids are pinned in
-- axonia-dev-realm.json to the literals used below, so entering once is all it takes.
INSERT INTO identity_user (organization_id, user_id, display_name, email, scim_id, arrival, created_at, updated_at, version) VALUES
    ('default', '11111111-1111-1111-1111-111111111111', 'Alice Anderson', 'alice@axonia.dev', '11111111-1111-1111-1111-111111111111', 'SYNCED', now(), now(), 0),
    ('acme', '44444444-4444-4444-4444-444444444444', 'Dave Diaz', 'dave@acme.dev', '44444444-4444-4444-4444-444444444444', 'FIRST_SIGN_IN', now(), now(), 0)
ON CONFLICT (organization_id, user_id) DO NOTHING;

-- alice's community, scoped to the Organization's boundary, contribution
-- policy fully open so members can contribute.
-- V46: organization_id removed from communities; V47: organization table reshaped.
INSERT INTO communities (organization_id, slug, name, description, status, kind_id,
                         can_start_series, can_edit_structure, can_queue_topics,
                         created_at, updated_at, version)
SELECT 'default', 'platform-guild', 'Platform Guild',
       'Seeded community: alice organizes, bob and carol contribute.', 'ACTIVE', k.id,
       TRUE, TRUE, TRUE, now(), now(), 0
FROM community_kind k
WHERE k.organization_id = 'default' AND k.label = 'Guild'
ON CONFLICT (organization_id, slug) DO NOTHING;

-- Memberships with staggered join dates so participation breadth varies.
-- V46: organization_id removed from memberships.
INSERT INTO memberships (organization_id, community_id, user_id, role, joined_at, updated_at, version)
SELECT 'default', c.id, m.user_id, m.role, now() - (m.days_ago || ' days')::interval, now(), 0
FROM communities c
CROSS JOIN (VALUES
    ('11111111-1111-1111-1111-111111111111', 'ORGANIZER', 60),
    ('22222222-2222-2222-2222-222222222222', 'MEMBER', 45),
    ('33333333-3333-3333-3333-333333333333', 'MEMBER', 20)
) AS m(user_id, role, days_ago)
WHERE c.organization_id = 'default' AND c.slug = 'platform-guild'
ON CONFLICT (organization_id, community_id, user_id) DO NOTHING;

-- Knowledge artifacts contributed by bob and carol (artifact has no natural unique
-- constraint, so a NOT EXISTS guard keeps the seed idempotent).
INSERT INTO artifact (organization_id, community_id, type_id, title, description, url,
                      contributor_user_id, status, search_document, created_at, updated_at, version)
SELECT 'default', c.id, t.id, a.title, a.description, a.url, a.contributor, 'ACTIVE',
       a.title || ' ' || a.description, now() - (a.days_ago || ' days')::interval, now(), 0
FROM communities c
JOIN artifact_type t ON t.organization_id = 'default' AND t.label = 'Notes'
CROSS JOIN (VALUES
    ('Platform onboarding notes', 'Everything a new platform engineer needs on day one.',
     'https://example.com/onboarding', '22222222-2222-2222-2222-222222222222', 14),
    ('Incident review walkthrough', 'How we ran the May incident review, with templates.',
     'https://example.com/incident-review', '33333333-3333-3333-3333-333333333333', 7)
) AS a(title, description, url, contributor, days_ago)
WHERE c.organization_id = 'default' AND c.slug = 'platform-guild'
  AND NOT EXISTS (SELECT 1 FROM artifact x
                  WHERE x.organization_id = 'default' AND x.community_id = c.id AND x.title = a.title);

-- Recognition: both artifacts surface as recognized contributions. Who gets credited is
-- resolved at read time from the artifact's contributor, not stored here.
INSERT INTO recognized_contribution (organization_id, contribution_type, contribution_id, community_id,
                                     title, occurred_at, created_at, updated_at, version)
SELECT a.organization_id, 'ARTIFACT_CAPTURED', a.id, a.community_id, a.title, a.created_at, now(), now(), 0
FROM artifact a
JOIN communities c ON c.id = a.community_id
WHERE a.organization_id = 'default' AND c.slug = 'platform-guild'
ON CONFLICT (organization_id, contribution_type, contribution_id) DO NOTHING;

-- …and get loved by distinct people (alice loves both; carol loves bob's — the guard
-- excludes self-loves, so carol never loves her own artifact).
INSERT INTO contribution_love (organization_id, recognized_contribution_id, lover_user_id,
                               created_at, updated_at, version)
SELECT rc.organization_id, rc.id, l.lover, now(), now(), 0
FROM recognized_contribution rc
JOIN artifact a ON a.organization_id = rc.organization_id AND a.id = rc.contribution_id
CROSS JOIN (VALUES
    ('11111111-1111-1111-1111-111111111111'),
    ('33333333-3333-3333-3333-333333333333')
) AS l(lover)
WHERE rc.organization_id = 'default' AND rc.contribution_type = 'ARTIFACT_CAPTURED'
  AND l.lover <> a.contributor_user_id
ON CONFLICT (organization_id, recognized_contribution_id, lover_user_id) DO NOTHING;
