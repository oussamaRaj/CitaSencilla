-- Citas que apunta el negocio para quien llama por teléfono y no tiene cuenta
ALTER TABLE appointments
    ALTER COLUMN client_id DROP NOT NULL,
    ADD COLUMN guest_name  VARCHAR(100),
    ADD COLUMN guest_phone VARCHAR(30),
    ADD CONSTRAINT appointments_client_or_guest CHECK ((client_id IS NULL) <> (guest_name IS NULL));
