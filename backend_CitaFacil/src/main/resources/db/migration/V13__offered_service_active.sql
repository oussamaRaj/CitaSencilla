-- Un servicio con citas no se puede borrar: deja de ofrecerse y las citas lo conservan
ALTER TABLE offered_service
    ADD COLUMN active BOOLEAN NOT NULL DEFAULT TRUE;
