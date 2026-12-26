-- Las sesiones abiertas antes de este momento ya no valen. Cambia al cambiar la contraseña o el correo.
ALTER TABLE users
    ADD COLUMN sessions_valid_from TIMESTAMP(6) WITH TIME ZONE;

-- Para contar las citas que tiene abiertas un cliente en un negocio
CREATE INDEX appointments_client_business ON appointments (client_id, business_id);
