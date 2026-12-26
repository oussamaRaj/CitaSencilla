-- Teléfono de las personas y cambio de correo con código.

ALTER TABLE users
    ADD COLUMN phone VARCHAR(20);

-- Correo nuevo al que se envió el código. Solo se usa al cambiar de correo
ALTER TABLE verification_codes
    ADD COLUMN new_email VARCHAR(255);

ALTER TABLE verification_codes
    DROP CONSTRAINT verification_codes_purpose_check,
    ADD CONSTRAINT verification_codes_purpose_check
        CHECK (purpose IN ('VERIFY_EMAIL', 'CHANGE_PASSWORD', 'RESET_PASSWORD', 'CHANGE_EMAIL'));
