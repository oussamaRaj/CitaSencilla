// Mensajes de Contacto y del chat. También llegan por correo a nuestro buzón
import { obtenerMensajes, obtenerResumen, resolverMensaje, responderMensaje } from "./api.js";
import { etiqueta, explicar, hacer, porId } from "./admin-comun.js";
import { mostrarAviso } from "./forms.js";
import { crear, crearBoton } from "./page.js";

const fechaHora = new Intl.DateTimeFormat("es-ES", { weekday: "long", day: "numeric", month: "long", hour: "numeric", minute: "2-digit" });

let resueltos = false;

// Número junto a la pestaña, para verlo desde cualquier apartado
export function mostrarPendientes(cantidad) {
    const marca = porId("mensajes-pendientes");
    marca.hidden = !cantidad;
    marca.textContent = cantidad > 99 ? "99+" : cantidad;
    porId("mensajes-leido").textContent = cantidad ? ` (${cantidad} pendientes)` : "";
    document.title = `${cantidad ? `(${cantidad}) ` : ""}Administración | CitaSencilla`;
}

export const actualizarPendientes = async () => mostrarPendientes((await obtenerResumen()).pendingMessages);

// Formulario para responder, dentro del propio mensaje
function crearRespuesta(mensaje, alCerrar) {
    const id = `respuesta-${mensaje.id}`;
    const texto = crear("textarea", { id, rows: "5", maxlength: "4000" });
    const error = crear("p", { clase: "error", role: "alert" });
    const enviar = crear("button", { clase: "boton", type: "submit", texto: "Enviar respuesta" });
    const formulario = crear("form", { clase: "mensaje-respuesta", novalidate: "" },
        crear("div", { clase: "campo" },
            crear("label", { for: id, texto: "Tu respuesta" }), texto,
            crear("span", { clase: "ayuda", texto: `Le llegará a ${mensaje.email} desde el correo de soporte.` })),
        error,
        crear("div", { clase: "ajuste-botones" }, enviar, crearBoton("Cancelar", "boton-texto", alCerrar)));

    formulario.addEventListener("submit", async (evento) => {
        evento.preventDefault();
        error.textContent = texto.value.trim() ? "" : "Escribe la respuesta.";
        if (error.textContent) {
            texto.focus();
            return;
        }
        enviar.disabled = true;
        enviar.textContent = "Enviando…";
        try {
            await responderMensaje(mensaje.id, texto.value.trim());
        } catch (problema) {
            // Lo escrito se queda para volver a intentarlo
            error.textContent = problema.estado === 503
                ? "El correo no ha salido. Tu respuesta sigue aquí: inténtalo dentro de unos minutos." : explicar(problema);
            enviar.disabled = false;
            enviar.textContent = "Enviar respuesta";
            return;
        }
        await pintarMensajes();
        mostrarAviso(`Respuesta enviada a ${mensaje.email}. El mensaje queda resuelto.`, true);
        porId("aviso").scrollIntoView({ block: "center" });
    });
    return { formulario, texto };
}

function crearMensaje(mensaje) {
    const responder = crearBoton(mensaje.replies.length ? "Responder otra vez" : "Responder",
        mensaje.resolved ? "boton boton-claro" : "boton", () => {
            const { formulario, texto } = crearRespuesta(mensaje, () => {
                formulario.remove();
                opciones.hidden = false;
                responder.focus();
            });
            opciones.hidden = true;
            opciones.after(formulario);
            texto.focus();
        });
    const opciones = crear("div", { clase: "opciones" }, responder,
        crearBoton(mensaje.resolved ? "Volver a abrir" : "Marcar como resuelto", "boton boton-claro", (evento) =>
            hacer(evento.currentTarget, () => resolverMensaje(mensaje.id, !mensaje.resolved),
                mensaje.resolved ? "Mensaje abierto otra vez." : "Mensaje resuelto.", pintarMensajes)));

    return crear("li", { clase: "mensaje" },
        crear("div", { clase: "mensaje-cabecera" },
            crear("b", {}, mensaje.userId ? crear("a", { href: `#usuario-${mensaje.userId}`, texto: mensaje.name }) : mensaje.name),
            ...(mensaje.topic ? [etiqueta(mensaje.topic)] : []),
            crear("time", { clase: "suave", datetime: mensaje.at, texto: fechaHora.format(new Date(mensaje.at)) })),
        crear("p", { clase: "mensaje-texto", texto: mensaje.message }),
        crear("p", { clase: "suave", texto: `${mensaje.email}${mensaje.userId ? "" : ". Sin iniciar sesión: el correo no está comprobado"}` }),
        ...mensaje.replies.map((respuesta) => crear("div", { clase: "mensaje-enviada" },
            crear("p", { clase: "suave", texto: `Respondiste el ${fechaHora.format(new Date(respuesta.at))}` }),
            crear("p", { clase: "mensaje-texto", texto: respuesta.text }))),
        opciones);
}

export async function pintarMensajes() {
    const pedido = resueltos;
    const [mensajes] = await Promise.all([obtenerMensajes(resueltos), actualizarPendientes()]);
    // Si se cambia de filtro deprisa, solo cuenta el último
    if (pedido !== resueltos) {
        return;
    }
    for (const boton of porId("filtros-mensajes").children) {
        boton.setAttribute("aria-pressed", String((boton.dataset.resueltos === "si") === resueltos));
    }
    porId("lista-mensajes").replaceChildren(...mensajes.map(crearMensaje));
    porId("sin-mensajes").hidden = mensajes.length > 0;
    porId("sin-mensajes").textContent = resueltos ? "Todavía no hay ninguno resuelto." : "No hay mensajes pendientes.";
}

export function prepararMensajes(intentar) {
    for (const boton of porId("filtros-mensajes").children) {
        boton.addEventListener("click", () => {
            resueltos = boton.dataset.resueltos === "si";
            intentar(pintarMensajes);
        });
    }
}
