package com.citafacil.notice;

/** Avisos por correo sobre una cita. toBusiness: lo recibe el dueño del negocio; si no, el cliente. */
public enum NoticeKind {
    REQUESTED(false),
    NEW_BOOKING(true),
    CONFIRMED(false),
    MOVED_BY_BUSINESS(false),
    MOVED_BY_CLIENT(true),
    CANCELLED_BY_BUSINESS(false),
    CANCELLED_BY_CLIENT(true),
    MOVED_BY_SUPPORT(true),
    CANCELLED_BY_SUPPORT(true),
    REMINDER(false);

    private final boolean toBusiness;

    NoticeKind(boolean toBusiness) {
        this.toBusiness = toBusiness;
    }

    public boolean isToBusiness() {
        return toBusiness;
    }
}
