-- Recordatorio por correo el día antes de la cita.
ALTER TABLE appointments
    ADD COLUMN reminder_sent BOOLEAN NOT NULL DEFAULT FALSE;
