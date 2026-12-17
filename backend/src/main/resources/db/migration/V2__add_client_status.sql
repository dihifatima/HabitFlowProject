-- Gestion des clients par l'admin : blocage et archivage (suppression logique)
ALTER TABLE public.client
    ADD COLUMN status        VARCHAR(255) NOT NULL DEFAULT 'ACTIVE',
    ADD COLUMN blocked_at    TIMESTAMP(6) WITHOUT TIME ZONE,
    ADD COLUMN block_reason  VARCHAR(255),
    ADD COLUMN archived_at   TIMESTAMP(6) WITHOUT TIME ZONE;

ALTER TABLE public.client
    ADD CONSTRAINT client_status_check
        CHECK (status IN ('ACTIVE', 'BLOCKED', 'ARCHIVED'));

CREATE INDEX idx_client_status ON public.client (status);