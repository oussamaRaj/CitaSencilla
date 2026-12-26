// Citas de un día, de todos los negocios, y las de una persona
import { cancelarCita, completarCita, confirmarCita, marcarNoVino, obtenerCitasDelDia } from "./api.js";
import { botonConPregunta, etiqueta, hacer, porId } from "./admin-comun.js";
import { aFecha, aTexto, diaLargo, horaCorta } from "./dates.js";
import { crear, crearBoton } from "./page.js";

const ESTADOS = { PENDING: "Por confirmar", CONFIRMED: "Confirmada", CANCELLED: "Cancelada", COMPLETED: "Atendida", NO_SHOW: "No vino" };

let dia = aTexto(new Date());

export function crearFilaCita(cita, refrescar, conFecha = false) {
    const cuando = aFecha(cita.appointmentDate, cita.startTime);
    const fila = crear("li", { clase: "agenda-fila", "data-estado": cita.status },
        crear("time", { texto: conFecha ? `${diaLargo(cita.appointmentDate)}, ${horaCorta(cita.startTime)}` : `${horaCorta(cita.startTime)} a ${horaCorta(cita.endTime)}` }),
        crear("div", {},
            conFecha ? "" : crear("b", {}, cita.clientId ? crear("a", { href: `#usuario-${cita.clientId}`, texto: cita.clientName }) : cita.clientName),
            crear("span", { texto: `${cita.offeredServiceName}${cita.professionalName ? ` con ${cita.professionalName}` : ""}, ` },
                crear("a", { href: `#negocio-${cita.businessId}`, texto: cita.businessName }))),
        etiqueta(ESTADOS[cita.status], cita.status));

    if (cita.status !== "PENDING" && cita.status !== "CONFIRMED") {
        return fila;
    }

    const acciones = crear("div", { clase: "opciones" });
    const pasada = cuando <= new Date();
    if (pasada) {
        acciones.append(crearBoton("Marcar como atendida", "boton", (evento) =>
            hacer(evento.currentTarget, () => completarCita(cita.id), "Cita marcada como atendida.", refrescar)),
        crearBoton("No vino", "boton boton-claro", (evento) =>
            hacer(evento.currentTarget, () => marcarNoVino(cita.id), "Apuntado: no vino.", refrescar)));
        // Lo que ya ha empezado ni se cambia ni se cancela
        fila.append(acciones);
        return fila;
    }
    if (cita.status === "PENDING") {
        acciones.append(crearBoton("Confirmar", "boton", (evento) =>
            hacer(evento.currentTarget, () => confirmarCita(cita.id), "Cita confirmada. El cliente recibirá un correo.", refrescar)));
    }
    acciones.append(crear("a", { clase: "boton boton-claro", href: `reserva.html?negocio=${cita.businessId}&cita=${cita.id}`, texto: "Cambiar hora" }));
    acciones.append(botonConPregunta({
        texto: "Cancelar",
        pregunta: `¿Cancelar la cita de ${cita.clientName}? Avisaremos por correo ${cita.clientId ? "al cliente y al negocio" : "al negocio. El cliente no tiene cuenta"}.`,
        si: "Sí, cancelar",
        no: "Mantener cita",
        accion: (boton) => hacer(boton, () => cancelarCita(cita.id), "Cita cancelada.", refrescar)
    }, acciones, fila));
    fila.append(acciones);
    return fila;
}

export async function pintarCitas() {
    const pedido = dia;
    porId("dia-citas").value = dia;
    porId("titulo-citas").textContent = diaLargo(dia);

    const citas = await obtenerCitasDelDia(dia);
    // Si se cambia de día deprisa, solo cuenta el último
    if (pedido !== dia) {
        return;
    }
    citas.sort((a, b) => a.startTime.localeCompare(b.startTime));
    porId("lista-citas-dia").replaceChildren(...citas.map((cita) => crearFilaCita(cita, pintarCitas)));
    porId("sin-citas").hidden = citas.length > 0;
}

export function prepararCitas(intentar) {
    const cambiar = (nuevo) => {
        dia = nuevo;
        intentar(pintarCitas);
    };
    const mover = (dias) => {
        const fecha = aFecha(dia);
        fecha.setDate(fecha.getDate() + dias);
        cambiar(aTexto(fecha));
    };
    porId("dia-citas").addEventListener("change", (evento) => evento.target.value && cambiar(evento.target.value));
    porId("dia-anterior").addEventListener("click", () => mover(-1));
    porId("dia-siguiente").addEventListener("click", () => mover(1));
}
