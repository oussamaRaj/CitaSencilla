// Lo que comparten las páginas que necesitan sesión
import { cerrarSesion, leerSesion } from "./session.js";

export const TIPOS = {
    BARBERSHOP: "Barbería",
    HAIR_SALON: "Peluquería",
    BEAUTY: "Estética y uñas",
    WELLNESS: "Masajes y bienestar",
    PERSONAL_TRAINING: "Entrenamiento personal",
    OTHER: "Otros"
};

// Enlace que solo ven el dueño de un negocio o el administrador
const EXTRA = {
    BUSINESS_OWNER: { clase: "extra", texto: "Mi negocio", href: "panel.html" },
    ADMIN: { clase: "extra", texto: "Admin", href: "admin.html" }
};

// Devuelve la sesión. Si no hay, lleva a iniciar sesión y devuelve null.
export function exigirSesion(destino) {
    document.getElementById("salir").addEventListener("click", salir);

    const sesion = leerSesion();
    // Con «Atrás», el navegador puede enseñar la página como estaba. Si ya se ha salido, no debe verse nada
    addEventListener("pageshow", (evento) => {
        if (evento.persisted && leerSesion()?.id !== sesion?.id) {
            document.body.hidden = true;
            location.reload();
        }
    });
    if (!sesion) {
        location.replace(`login.html?ir=${destino}`);
    } else if (EXTRA[sesion.rol] && !document.querySelector(".cabecera-panel")) {
        document.querySelector(".cabecera .cuenta").before(crear("a", EXTRA[sesion.rol]));
    }
    return sesion;
}

const DURA_LA_DESPEDIDA = 1500;

// La sesión se cierra al momento. Después baja la persiana, como en una tienda, para que se note
function salir() {
    // Una página con algo sin guardar puede pedir que se espere
    if (!dispatchEvent(new Event("salir", { cancelable: true }))) {
        return;
    }
    cerrarSesion();

    const cartel = crear("div", { clase: "persiana-cartel", role: "alert" });
    for (const parte of document.body.children) {
        parte.inert = true;
    }
    document.body.append(crear("div", { clase: "persiana" }, cartel));
    // Se escribe cuando ya está en la página: así también lo leen los lectores de pantalla
    cartel.append(crear("b", { texto: "Sesión cerrada" }), crear("span", { texto: "Hasta pronto" }));
    setTimeout(() => location.replace("../index.html"), DURA_LA_DESPEDIDA);
}

// Mensaje para la persona. Si la sesión ha caducado, la lleva a entrar otra vez.
export function explicarError(error, destino) {
    if (error.estado === 401) {
        cerrarSesion();
        location.replace(`login.html?motivo=caducada&ir=${destino}`);
        return "Tu sesión ha caducado.";
    }
    // El permiso de dueño va dentro del token: tras aprobar el negocio hace falta uno nuevo
    if (error.estado === 403) {
        return "Tu cuenta no tiene permiso para esto. Si acaban de aprobar tu negocio, cierra la sesión y vuelve a entrar.";
    }
    return error.message;
}

// "Corte en Peluquería Nuria, con Marcos"
export const describirCita = (cita) =>
    `${cita.offeredServiceName} en ${cita.businessName}${cita.professionalName ? `, con ${cita.professionalName}` : ""}`;

// La dirección abre el mapa y el teléfono, la llamada. Lo que el negocio no ha puesto no sale
export function enlacesNegocio(direccion, telefono) {
    const mapa = direccion && crear("a", {
        texto: direccion,
        href: `https://www.google.com/maps/search/?${new URLSearchParams({ api: 1, query: direccion })}`,
        target: "_blank",
        rel: "noopener",
        "aria-label": `${direccion}, ver en el mapa`
    });
    const llamar = telefono && crear("a", { texto: telefono, href: `tel:${telefono.replace(/[^\d+]/g, "")}`, "aria-label": `Llamar al ${telefono}` });
    return [mapa, llamar].filter(Boolean);
}

// Quita mayúsculas y tildes para que "peluqueria" encuentre "Peluquería"
export const simplificar = (texto) => texto.normalize("NFD").replace(/\p{Diacritic}/gu, "").toLowerCase();

// "15 €" y "22,50 €"
const euros = new Intl.NumberFormat("es-ES", { style: "currency", currency: "EUR" });
export const precio = (valor) => euros.format(valor).replace(",00", "");

// Crea un elemento con textContent, nunca innerHTML: los nombres los escriben otras personas
export function crear(etiqueta, { texto, clase, ...atributos } = {}, ...hijos) {
    const elemento = document.createElement(etiqueta);
    if (texto !== undefined) {
        elemento.textContent = texto;
    }
    if (clase) {
        elemento.className = clase;
    }
    for (const [nombre, valor] of Object.entries(atributos)) {
        elemento.setAttribute(nombre, valor);
    }
    elemento.append(...hijos);
    return elemento;
}

export function crearBoton(texto, clase, alPulsar) {
    const boton = crear("button", { type: "button", clase, texto });
    boton.addEventListener("click", alPulsar);
    return boton;
}

/* Movimiento */

const quieto = matchMedia("(prefers-reduced-motion: reduce)");

// Cambia la página con una transición: lo que lleva el mismo view-transition-name se mueve a su nuevo sitio
export async function conTransicion(cambio) {
    if (!document.startViewTransition || quieto.matches || document.hidden) {
        cambio();
        return;
    }
    const transicion = document.startViewTransition(cambio);
    // Si empieza otra antes de que acabe esta, el navegador la corta y no pasa nada
    transicion.ready.catch(() => {});
    transicion.finished.catch(() => {});
    await transicion.updateCallbackDone;
}

// Lo que acaba de cargarse aparece poco a poco, en vez de saltar
export function aparecer(...elementos) {
    for (const elemento of elementos) {
        elemento?.animate?.([{ opacity: 0 }, { opacity: 1 }], { duration: 200, easing: "ease" });
    }
}
