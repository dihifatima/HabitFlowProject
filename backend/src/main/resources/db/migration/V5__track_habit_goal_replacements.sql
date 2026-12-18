ALTER TABLE public.habit_goal
    ADD COLUMN replaced_goal_id uuid REFERENCES public.habit_goal (id),
    ADD COLUMN replaced_goal_valid_until date,
    ADD CONSTRAINT ck_habit_goal_replaced_end
        CHECK (replaced_goal_valid_until IS NULL OR
               (replaced_goal_id IS NOT NULL AND replaced_goal_valid_until > valid_from));

-- The previous API could shorten a target only when scheduling a replacement.
UPDATE public.habit_goal AS replacement
SET replaced_goal_id = predecessor.id
FROM public.habit_goal AS predecessor
WHERE predecessor.habit_id = replacement.habit_id
  AND predecessor.valid_until = replacement.valid_from;
