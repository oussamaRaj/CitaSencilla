// Administración. Quien decide si alguien es administrador es el backend, no esta página.
// Cada apartado y cada ficha tiene su dirección: #negocios, #negocio-12, #usuario-5...
import { obtenerAcciones, obtenerResumen, obtenerVerificacion } from "./api.js";
import { pintarCitas, prepararCitas } from "./admin-citas.js";
import { enlaceFila, etiqueta, explicar, porId } from "./admin-comun.js";
import { cargarNegocios, describirSuscripcion, pintarFichaNegocio, pintarNegocios } from "./admin-negocios.js";
import { actualizarPendientes, mostrarPendientes, pintarMensajes, prepararMensajes } from "./admin-mensajes.js";
import { pintarFichaUsuario, pintarUsuarios, prepararUsuarios } from "./admin-usuarios.js";
import { mostrarAviso } from "./forms.js";
import { aparecer, crear, exigirSesion } from "./page.js";

const DIAS_DE_AVISO = 3;
const REVISAR_MENSAJES = 60000;

/* Inicio */

// Lo más urgente primero
function buscarProblemas(negocios) {
    const publicados = negocios.filter((negocio) => negocio.status === "APPROVED");
    return [
        [negocios.filter((negocio) => negocio.status === "PENDING"), "Espera tu revisión", "Revisar"],
        [publicados.filter(({ subscription }) => subscription.billing === "PAST_DUE"), "Ha fallado el cobro", "Cobro fallido"],
        [publicados.filter(({ subscription }) => subscription.status === "EXPIRED"), "No recibe reservas", "Caducado"],
        [publicados.filter(({ subscription }) => subscription.status === "TRIAL" && subscription.billing === "NONE" && subscription.daysLeft <= DIAS_DE_AVISO), "Se le acaba el tiempo gratis", "Termina pronto"]
    ].flatMap(([lista, motivo, nombre]) => lista.map((negocio) => enlaceFila(
        `#negocio-${negocio.id}`, negocio.name,
        negocio.status === "PENDING" ? `${motivo}. ${negocio.ownerName}` : `${motivo}. ${describirSuscripcion(negocio.subscription)}`,
        etiqueta(nombre, "PENDING"))));
}

async function pintarInicio() {
    const [resumen, negocios] = await Promise.all([obtenerResumen(), cargarNegocios()]);
    const cifras = [
        [negocios.filter((negocio) => negocio.status === "APPROVED").length, "negocios publicados", "#negocios"],
        [resumen.clients, "clientes", "#usuarios"],
        [resumen.appointmentsToday, "citas hoy", "#citas"],
        [resumen.appointmentsNextWeek, "citas en 7 días", "#citas"]
    ];
    porId("cifras").replaceChildren(...cifras.map(([cantidad, nombre, href]) =>
        crear("li", {}, crear("a", { href }, crear("b", { texto: cantidad }), ` ${nombre}`))));

    mostrarPendientes(resumen.pendingMessages);
    const problemas = buscarProblemas(negocios);
    if (resumen.pendingMessages) {
        problemas.unshift(enlaceFila("#mensajes",
            resumen.pendingMessages === 1 ? "1 mensaje de contacto" : `${resumen.pendingMessages} mensajes de contacto`,
            "Esperan tu respuesta.", etiqueta("Responder", "PENDING")));
    }
    porId("problemas").replaceChildren(...problemas);
    porId("sin-problemas").hidden = problemas.length > 0;
}

/* Registro */

const HECHOS = {
    "PATCH /admin/businesses/{id}/approve": "Publicó el negocio",
    "PATCH /admin/businesses/{id}/reject": "Rechazó el negocio",
    "PATCH /admin/businesses/{id}/suspend": "Suspendió el negocio",
    "PATCH /admin/businesses/{id}/free-until": "Dio tiempo gratis",
    "PATCH /admin/businesses/{id}/owner": "Cambió el dueño",
    "PATCH /businesses/{id}": "Cambió los datos del negocio",
    "PUT /working_hours/business/{businessId}": "Cambió el horario",
    "POST /closed-periods/business/{businessId}": "Cerró unos días",
    "DELETE /closed-periods/{id}": "Quitó un cierre",
    "POST /offered-services": "Añadió un servicio",
    "PATCH /offered-services/{id}": "Cambió un servicio",
    "DELETE /offered-services/{id}": "Quitó un servicio",
    "POST /professionals": "Añadió a alguien al equipo",
    "PATCH /professionals/{id}": "Cambió el nombre de un profesional",
    "DELETE /professionals/{id}": "Quitó a alguien del equipo",
    "PATCH /appointments/{id}": "Cambió la hora de una cita",
    "PATCH /appointments/{id}/confirm": "Confirmó una cita",
    "PATCH /appointments/{id}/complete": "Marcó una cita como atendida",
    "PATCH /appointments/{id}/no-show": "Apuntó que no vino",
    "PATCH /appointments/{id}/cancel": "Canceló una cita",
    "POST /appointments": "Reservó una cita",
    "POST /appointments/business/{businessId}": "Añadió una cita",
    "PUT /admin/users/{id}": "Cambió el nombre o el teléfono",
    "PATCH /admin/users/{id}/email": "Cambió el correo",
    "POST /admin/users/{id}/verify-email": "Dio por bueno el correo",
    "POST /admin/users/{id}/password-reset": "Envió un código de contraseña",
    "PATCH /admin/users/{id}/blocked": "Bloqueó o desbloqueó la cuenta",
    "POST /admin/users/{id}/erase": "Eliminó la cuenta",
    "POST /admin/messages/{id}/reply": "Respondió a un mensaje",
    "PATCH /admin/messages/{id}/resolved": "Resolvió o volvió a abrir un mensaje",
    "POST /admin/two-factor/setup": "Empezó a activar su código del móvil",
    "POST /admin/two-factor/enable": "Activó su código del móvil",
    "POST /admin/two-factor/disable": "Quitó su código del móvil"
};
// El detalle de una acción es un día o el motivo que se escribió
const ES_DIA = /^\d{4}-\d{2}-\d{2}$/;
const FICHA = { USER: "usuario", BUSINESS: "negocio" };
const fechaHora = new Intl.DateTimeFormat("es-ES", { day: "numeric", month: "long", hour: "numeric", minute: "2-digit" });

async function pintarRegistro() {
    const acciones = await obtenerAcciones();
    porId("sin-acciones").hidden = acciones.length > 0;
    porId("acciones").replaceChildren(...acciones.map((accion) => {
        const ficha = FICHA[accion.targetType];
        const nombre = accion.target ?? "";
        return crear("li", {},
            crear("time", { datetime: accion.at, clase: "suave", texto: fechaHora.format(new Date(accion.at)) }),
            crear("span", {}, `${HECHOS[accion.action] ?? accion.action}${ES_DIA.test(accion.detail) ? ` (hasta el ${accion.detail.split("-").reverse().join("/")})` : ""}${nombre ? ": " : ""}`,
                ficha && nombre ? crear("a", { href: `#${ficha}-${accion.targetId}`, texto: nombre }) : nombre,
                accion.detail && !ES_DIA.test(accion.detail) ? `. Motivo: ${accion.detail}` : ""),
            crear("span", { clase: "suave", texto: accion.admin ?? "" }));
    }));
}

/* Apartados */

const VISTAS = {
    inicio: pintarInicio,
    negocios: async () => {
        await cargarNegocios();
        pintarNegocios();
    },
    usuarios: pintarUsuarios,
    citas: pintarCitas,
    mensajes: pintarMensajes,
    registro: pintarRegistro
};
const FICHAS = { negocio: ["negocios", pintarFichaNegocio], usuario: ["usuarios", pintarFichaUsuario] };

async function intentar(accion) {
    try {
        await accion();
        return true;
    } catch (error) {
        mostrarAviso(error.estado === 403 ? "Esta página es solo para administradores." : explicar(error));
        return false;
    }
}

let apertura = 0;

async function abrir() {
    const esta = ++apertura;
    const [, tipo, id] = location.hash.match(/^#(negocio|usuario)-(\d+)$/) ?? [];
    const pedida = location.hash.slice(1);
    const vista = tipo ? FICHAS[tipo][0] : Object.hasOwn(VISTAS, pedida) ? pedida : "inicio";

    mostrarAviso("");
    for (const enlace of porId("pestanas").children) {
        enlace.setAttribute("aria-current", String(enlace.hash === `#${vista}`));
    }
    for (const seccion of document.querySelectorAll(".vista")) {
        seccion.hidden = true;
    }
    porId("estado").hidden = false;

    // La ficha se prepara aparte: si se abre otra mientras carga, no se mezclan
    const contenido = crear("div", { clase: "ficha" });
    const bien = await intentar(tipo ? () => FICHAS[tipo][1](Number(id), contenido) : VISTAS[vista]);
    if (esta !== apertura) {
        return;
    }
    porId("estado").hidden = true;
    if (!bien) {
        return;
    }
    if (tipo) {
        porId("volver").href = `#${vista}`;
        porId("ficha-contenido").replaceChildren(contenido);
    }
    porId(tipo ? "ficha" : vista).hidden = false;
    aparecer(porId(tipo ? "ficha" : vista));
    scrollTo(0, 0);
    if (tipo) {
        contenido.querySelector("h1").focus({ preventScroll: true });
    }
}

// Recuerda al administrador que proteja su cuenta. Si la consulta falla, no molesta.
async function comprobarVerificacion() {
    const { enabled } = await obtenerVerificacion();
    porId("proteger").hidden = enabled;
}

if (exigirSesion("admin")) {
    prepararCitas(intentar);
    prepararUsuarios(intentar);
    prepararMensajes(intentar);
    // Mientras la página está abierta, el número se pone al día solo
    const revisar = () => document.hidden || actualizarPendientes().catch(() => {});
    revisar();
    setInterval(revisar, REVISAR_MENSAJES);
    addEventListener("hashchange", abrir);
    abrir();
    comprobarVerificacion().catch(() => {});
}
