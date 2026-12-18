CREATE TABLE public.habit_record (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    habit_id uuid NOT NULL REFERENCES public.habit (id) ON DELETE CASCADE,
    record_date date NOT NULL,
    quantity numeric(12,3) NOT NULL CHECK (quantity >= 0 AND quantity <> 'NaN'::numeric),
    client_key uuid NOT NULL,
    CONSTRAINT uk_habit_record_client_key UNIQUE (habit_id, client_key)
);

CREATE INDEX idx_habit_record_history
    ON public.habit_record (habit_id, record_date DESC, id);
