ALTER TABLE public.category
    ADD COLUMN owner_id bigint,
    ADD CONSTRAINT fk_category_owner FOREIGN KEY (owner_id)
        REFERENCES public.client (id) ON DELETE RESTRICT;

DROP INDEX public.uk_category_name_lower;

CREATE UNIQUE INDEX uk_category_common_name_lower
    ON public.category (lower(name)) WHERE owner_id IS NULL;
CREATE UNIQUE INDEX uk_category_personal_name_lower
    ON public.category (owner_id, lower(name)) WHERE owner_id IS NOT NULL;

CREATE TABLE public.habit (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_id bigint NOT NULL REFERENCES public.client (id) ON DELETE RESTRICT,
    category_id bigint NOT NULL,
    title varchar(90) NOT NULL CHECK (btrim(title) <> ''),
    description varchar(400),
    unit varchar(16) NOT NULL CHECK (btrim(unit) <> ''),
    frequency varchar(6) NOT NULL CHECK (frequency IN ('DAILY', 'WEEKLY')),
    start_date date NOT NULL,
    archived_on date CHECK (archived_on >= start_date),
    created_at timestamp(6) without time zone NOT NULL DEFAULT now(),
    updated_at timestamp(6) without time zone NOT NULL DEFAULT now(),
    CONSTRAINT fk_habit_category FOREIGN KEY (category_id)
        REFERENCES public.category (id) ON DELETE RESTRICT
);

CREATE INDEX idx_habit_owner ON public.habit (owner_id);
CREATE INDEX idx_habit_category ON public.habit (category_id);

CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public;

CREATE TABLE public.habit_goal (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    habit_id uuid NOT NULL REFERENCES public.habit (id) ON DELETE RESTRICT,
    target numeric(12,3) NOT NULL CHECK (target > 0),
    valid_from date NOT NULL,
    valid_until date CHECK (valid_until > valid_from),
    CONSTRAINT uk_habit_goal_start UNIQUE (habit_id, valid_from),
    CONSTRAINT ex_habit_goal_overlap EXCLUDE USING gist (
        habit_id WITH =,
        daterange(valid_from, valid_until, '[)') WITH &&
    )
);
