// Páginas a las que se puede ir después de entrar: ?ir=alta, por ejemplo.
// Es una lista cerrada para que un enlace no pueda llevar a otra web.
const DESTINOS = {
    negocios: "negocios.html",
    citas: "citas.html",
    alta: "alta.html",
    panel: "panel.html",
    admin: "admin.html",
    cuenta: "cuenta.html"
};

const parametros = new URLSearchParams(location.search);

export const destino = Object.hasOwn(DESTINOS, parametros.get("ir")) ? parametros.get("ir") : "negocios";
export const motivo = parametros.get("motivo");

// Si no se pidió ninguna página, cada persona empieza en la suya
const INICIO = { BUSINESS_OWNER: "panel.html", ADMIN: "admin.html" };

export const paginaPara = (rol) =>
    parametros.has("ir") ? DESTINOS[destino] : INICIO[rol] ?? DESTINOS.negocios;
