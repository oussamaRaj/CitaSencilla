package com.citafacil.entity.business;

public enum BusinessStatus {
    PENDING,    // Solicitado, a la espera del administrador
    APPROVED,   // Visible y acepta reservas
    REJECTED,   // Solicitud rechazada
    SUSPENDED   // Oculto temporalmente, conserva sus datos
}
