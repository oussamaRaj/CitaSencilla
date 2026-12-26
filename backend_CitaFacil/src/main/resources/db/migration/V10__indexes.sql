-- Índices para lo que más se consulta: la agenda de un negocio, sus servicios y su horario
CREATE INDEX appointments_business_date ON appointments (business_id, appointment_date);
CREATE INDEX appointments_date ON appointments (appointment_date);
CREATE INDEX businesses_owner ON businesses (owner_id);
CREATE INDEX offered_service_business ON offered_service (business_id);
CREATE INDEX working_hours_business ON working_hours (business_id);
CREATE INDEX professionals_business ON professionals (business_id);
