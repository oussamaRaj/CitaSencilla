import { cancelarCita, obtenerCitasDe } from "./api.js";
import { botonCalendario } from "./calendario.js";
import { aFecha, diaLargo, horaCorta } from "./dates.js";
import { aparecer, conTransicion, crear, crearBoton, describirCita, enlacesNegocio, exigirSesion, explicarError } from "./page.js";

const ESTADOS = {
    PENDING: "Pendiente de confirmar",
    CONFIRMED: "Confirmada",
    CANCELLED: "Cancelada",
    COMPLETED: "Completada",
    NO_SHOW: "No asististe"
};

const ANTERIORES_VISIBLES = 5;

const estado = document.getElementById("estado");
const aviso = document.getElementById("aviso");
const verTodas = document.getElementById("ver-todas");
const sesion = exigirSesion("citas");

const cuando = (cita) => aFecha(cita.appointmentDate, cita.startTime);
const fechaLarga = (cita) => `${diaLargo(cita.appointmentDate)}, ${horaCorta(cita.startTime)}`;

// Al cancelar una cita, las demás se mueven a su nuevo sitio en vez de saltar
function seguir(elemento, cita) {
    elemento.style.viewTransitionName = `cita-${cita.id}`;
    return elemento;
}

// Los botones de cambiar y cancelar. Cancelar pide confirmación en la misma cita.
function crearAcciones(cita, contenedor) {
    const pregunta = crear("div", { clase: "confirmar", role: "alert" });
    const cancelar = crearBoton("Cancelar cita", "boton boton-claro boton-peligro", () => {
        pregunta.replaceChildren(
            crear("p", { texto: "¿Cancelar esta cita? La hora quedará libre para otra persona." }),
            crearBoton("Sí, cancelar", "boton boton-si", async (evento) => {
                evento.currentTarget.disabled = true;
                try {
                    await cancelarCita(cita.id);
                    const citas = await obtenerCitasDe(sesion.id);
                    await conTransicion(() => pintar(citas));
                } catch (error) {
                    aviso.textContent = explicarError(error, "citas");
                    aviso.hidden = false;
                    pregunta.remove();
                }
            }),
            crearBoton("Mantener cita", "boton boton-claro", () => {
                pregunta.remove();
                cancelar.focus();
            })
        );
        contenedor.append(pregunta);
    });

    return crear("div", { clase: "opciones" },
        botonCalendario(cita),
        crear("a", {
            clase: "boton boton-claro",
            texto: "Cambiar hora",
            href: `reserva.html?negocio=${cita.businessId}&cita=${cita.id}`
        }),
        cancelar
    );
}

function crearProxima(cita) {
    const tarjeta = crear("section", { clase: "proxima" },
        crear("div", {},
            crear("h2", { texto: "Tu próxima cita" }),
            crear("p", { clase: "resumen-fecha", texto: fechaLarga(cita) }),
            crear("p", { texto: describirCita(cita) }),
            crear("p", { clase: "contacto" }, ...enlacesNegocio(cita.businessAddress, cita.businessPhone)),
            crear("p", { clase: "etiqueta", "data-estado": cita.status, texto: ESTADOS[cita.status] })
        )
    );
    tarjeta.append(crearAcciones(cita, tarjeta));
    return seguir(tarjeta, cita);
}

// Lleva a la reserva con el mismo servicio y la misma persona ya elegidos
function crearRepetir(cita) {
    const datos = new URLSearchParams({ negocio: cita.businessId, servicio: cita.offeredServiceId });
    if (cita.professionalId) {
        datos.set("profesional", cita.professionalId);
    }
    return crear("a", {
        clase: "boton boton-claro",
        texto: "Repetir",
        href: `reserva.html?${datos}`,
        "aria-label": `Repetir la cita: ${describirCita(cita)}`
    });
}

function crearFila(cita, conAcciones) {
    // Una cita pasada que el negocio no ha cerrado no se muestra como pendiente
    const abierta = cita.status === "PENDING" || cita.status === "CONFIRMED";
    const texto = !conAcciones && abierta ? "Pasada" : ESTADOS[cita.status];
    const fila = crear("li", { clase: "cita" },
        crear("span", { clase: "cita-fecha", texto: fechaLarga(cita) }),
        crear("span", { clase: "cita-datos", texto: describirCita(cita) }),
        crear("span", { clase: "etiqueta", "data-estado": conAcciones ? cita.status : "", texto })
    );
    fila.append(conAcciones ? crearAcciones(cita, fila) : crearRepetir(cita));
    return seguir(fila, cita);
}

function pintarLista(id, citas, conAcciones) {
    const seccion = document.getElementById(id);
    seccion.hidden = citas.length === 0;
    seccion.querySelector("ul").replaceChildren(...citas.map((cita) => crearFila(cita, conAcciones)));
}

function pintar(citas) {
    const ahora = new Date();
    const vigente = (cita) => (cita.status === "PENDING" || cita.status === "CONFIRMED") && cuando(cita) >= ahora;

    const [proxima, ...siguientes] = citas.filter(vigente).sort((a, b) => cuando(a) - cuando(b));
    const anteriores = citas.filter((cita) => !vigente(cita)).sort((a, b) => cuando(b) - cuando(a));

    aviso.hidden = true;
    estado.hidden = Boolean(proxima);
    estado.textContent = "No tienes ninguna cita pendiente.";
    document.getElementById("proxima").replaceChildren(...(proxima ? [crearProxima(proxima)] : []));
    pintarLista("siguientes", siguientes, true);
    pintarLista("anteriores", anteriores.slice(0, ANTERIORES_VISIBLES), false);
    verTodas.hidden = anteriores.length <= ANTERIORES_VISIBLES;
    verTodas.textContent = `Ver las ${anteriores.length}`;
    verTodas.onclick = () => {
        pintarLista("anteriores", anteriores, false);
        verTodas.hidden = true;
        document.querySelector(`#anteriores li:nth-child(${ANTERIORES_VISIBLES + 1}) a`).focus();
    };
}

if (sesion) {
    obtenerCitasDe(sesion.id).then((citas) => {
        pintar(citas);
        aparecer(...["proxima", "siguientes", "anteriores"].map((id) => document.getElementById(id)));
    }).catch((error) => {
        estado.textContent = explicarError(error, "citas");
    });
}
