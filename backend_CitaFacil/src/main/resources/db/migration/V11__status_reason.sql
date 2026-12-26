-- Motivo por el que se rechaza o se suspende un negocio. Lo lee su dueño y también le llega por correo.
ALTER TABLE businesses
    ADD COLUMN status_reason VARCHAR(500);

-- El registro de administración guarda también el motivo
ALTER TABLE admin_actions
    ALTER COLUMN detail TYPE VARCHAR(500);
