-- Which part of an uploaded image survives its frame (roadmap 0071).
--
-- The banner is a wide frame and every photograph anyone uploads is roughly 4:3 or 3:2, so the
-- product has always been cropping the majority of the image away and choosing the surviving band
-- by centring blindly. On a 1200x900 photo the old 160px letterbox showed under a third of the
-- height, and centring aimed that third at the sky. The crop is not an accident to prevent, it is a
-- decision made on every hero that until now had no owner. These columns give it one.
--
-- Percentages rather than pixels, because the value is an object-position and must survive the
-- card being rendered at any width. Nullable, and null means centre: that is exactly true of every
-- image uploaded before this, and it keeps the meaning of "unset" distinct from a deliberate 50/50.
--
-- Per asset rather than per community, because the point describes an image. Replacing or removing
-- an image clears its pair; see LookAndFeelService.
ALTER TABLE communities
    ADD COLUMN hero_focus_x SMALLINT,
    ADD COLUMN hero_focus_y SMALLINT,
    ADD COLUMN badge_focus_x SMALLINT,
    ADD COLUMN badge_focus_y SMALLINT;
