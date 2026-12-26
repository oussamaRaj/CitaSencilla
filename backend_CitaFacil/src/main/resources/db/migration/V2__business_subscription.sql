-- Suscripción mensual de los negocios: mes gratis y fecha hasta la que han pagado.

ALTER TABLE businesses
    ADD COLUMN trial_ends_on DATE,
    ADD COLUMN paid_until    DATE;

-- Los negocios que ya se habían aprobado empiezan hoy su mes gratis
UPDATE businesses
SET trial_ends_on = CURRENT_DATE + INTERVAL '1 month'
WHERE status IN ('APPROVED', 'SUSPENDED');
