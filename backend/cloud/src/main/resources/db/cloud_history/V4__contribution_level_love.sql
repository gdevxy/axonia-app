-- A love credits the contribution; who receives that credit is derived from the owning
-- bounded context at read time, so a presenter added later inherits and a removed one loses it.
ALTER TABLE recognized_contribution DROP COLUMN contributor_user_id;
