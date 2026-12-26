// Panel: apuntar la cita de alguien que ha llamado y cambiar la hora de una que ya existe
import { apuntarCita, cambiarCita, obtenerHorasLibres } from "./api.js";
import { aTexto, diaLargo, horaCorta } from "./dates.js";
import { conBotonOcupado, mostrarAviso, mostrarErrores } from "./forms.js";
import { crear, crearBoton, explicarError } from "./page.js";

const porId = (id) => document.getElementById(id);
const formulario = porId("formulario-cita");
const { cliente, telefono, servicio, profesional, fecha } = formulario.elements;
const CAMPOS = ["cita-cliente", "cita-telefono", "cita-servicio", "cita-fecha", "cita-horas"];

let negocioId;
let cambiando = null;   // La cita que se cambia. Null: es una nueva
let conocidos = [];
let hora;
let consulta = 0;
let volverA;
let alGuardar;

function elegirHora(texto, boton) {
    hora = texto;
    for (const otro of porId("cita-horas").querySelectorAll("button")) {
        otro.setAttribute("aria-pressed", String(otro === boton));
    }
    porId("cita-horas-error").textContent = "";
}

function crearHora(texto) {
    const boton = crearBoton(horaCorta(texto), "opcion", () => elegirHora(texto, boton));
    boton.setAttribute("aria-pressed", "false");
    return boton;
}

async function cargarHoras() {
    // Si se cambia de día deprisa, solo cuenta la última consulta
    const esta = ++consulta;
    const estado = porId("cita-estado");
    hora = undefined;
    porId("cita-horas").replaceChildren();
    porId("cita-horas-error").textContent = "";

    if (!fecha.value || !servicio.value) {
        estado.textContent = "Elige un día para ver las horas libres.";
        return;
    }
    estado.textContent = "Buscando horas libres…";
    try {
        const libres = (await obtenerHorasLibres(negocioId, servicio.value, fecha.value, profesional.value, cambiando?.id))
            // La hora que ya tiene no es un cambio
            .filter((texto) => !cambiando || fecha.value !== cambiando.appointmentDate || texto !== cambiando.startTime);
        if (esta === consulta) {
            estado.textContent = libres.length ? diaLargo(fecha.value) : "No quedan horas libres ese día. Prueba con otro.";
            porId("cita-horas").replaceChildren(...libres.map(crearHora));
        }
    } catch (error) {
        if (esta === consulta) {
            estado.textContent = explicarError(error, "panel");
        }
    }
}

const opciones = (lista) => lista.map(({ id, name, durationMinutes }) =>
    crear("option", { value: id, texto: durationMinutes ? `${name}, ${durationMinutes} min` : name }));

/** datos: { negocio, servicios, equipo, clientes, dia, cliente, cita }. Con cita, se cambia la hora de esa. */
export function abrirCita(datos) {
    negocioId = datos.negocio.id;
    cambiando = datos.cita ?? null;
    conocidos = datos.clientes;
    volverA = document.activeElement;

    mostrarAviso("");
    formulario.reset();
    mostrarErrores(Object.fromEntries(CAMPOS.map((campo) => [campo, ""])));
    porId("cita-titulo").textContent = cambiando ? `Cambiar la hora de ${cambiando.clientName}` : "Añadir cita";
    porId("cita-ayuda").textContent = !cambiando ? "Para quien te llama o te la pide en persona. Queda confirmada."
        : `Ahora es el ${diaLargo(cambiando.appointmentDate).toLowerCase()} a las ${horaCorta(cambiando.startTime)}. ${cambiando.clientId ? "Le avisaremos por correo." : "No tiene cuenta: avísale tú del cambio."}`;
    porId("cita-guardar").textContent = cambiando ? "Guardar la hora nueva" : "Guardar cita";

    // Al cambiarla, la persona, el servicio y quién la atiende son los mismos
    porId("cita-persona").hidden = Boolean(cambiando);
    porId("cita-que").hidden = Boolean(cambiando);
    porId("cita-conocidos").replaceChildren(...conocidos.map(({ nombre }) => crear("option", { value: nombre })));
    // El servicio de una cita puede haber dejado de ofrecerse
    const retirado = cambiando && !datos.servicios.some(({ id }) => id === cambiando.offeredServiceId);
    servicio.replaceChildren(...opciones(retirado ? [{ id: cambiando.offeredServiceId, name: cambiando.offeredServiceName }] : datos.servicios));
    profesional.replaceChildren(crear("option", { value: "", texto: "Quien esté libre" }), ...opciones(datos.equipo));
    porId("cita-con").hidden = datos.equipo.length < 2;
    if (cambiando) {
        servicio.value = cambiando.offeredServiceId;
        profesional.value = cambiando.professionalId ?? "";
    }

    if (datos.cliente) {
        cliente.value = datos.cliente.nombre;
        telefono.value = datos.cliente.telefono ?? "";
        // Lo normal es que repita
        const ultimo = datos.cliente.citas.at(-1);
        if (datos.servicios.some(({ id }) => id === ultimo.offeredServiceId)) {
            servicio.value = ultimo.offeredServiceId;
        }
    }

    const hoy = aTexto(new Date());
    fecha.min = hoy;
    fecha.value = [cambiando?.appointmentDate, datos.dia, hoy].find((dia) => dia >= hoy);
    formulario.hidden = false;
    (cambiando ? fecha : cliente).focus();
    formulario.scrollIntoView({ block: "nearest" });
    return cargarHoras();
}

export function cerrarCita() {
    formulario.hidden = true;
    consulta++;
}

async function guardar(evento) {
    evento.preventDefault();
    const cifras = telefono.value.replace(/\D/g, "").length;
    if (!mostrarErrores({
        "cita-cliente": cambiando || cliente.value.trim() ? "" : "Escribe su nombre.",
        "cita-telefono": cambiando || !telefono.value.trim() || (cifras >= 9 && cifras <= 15) ? "" : "Escribe un teléfono de al menos 9 cifras o déjalo vacío.",
        "cita-fecha": fecha.value >= fecha.min ? "" : "Elige un día a partir de hoy.",
        "cita-horas": hora ? "" : "Elige una hora."
    })) {
        return;
    }

    const era = cambiando;
    await conBotonOcupado("Guardando…", async () => {
        try {
            const cita = era ? await cambiarCita(era.id, fecha.value, hora) : await apuntarCita(negocioId, {
                clientName: cliente.value.trim(),
                clientPhone: telefono.value.trim(),
                serviceId: Number(servicio.value),
                professionalId: Number(profesional.value) || null,
                date: fecha.value,
                startTime: hora
            });
            cerrarCita();
            await alGuardar(cita, `${era ? "Hora cambiada" : "Cita guardada"}: ${cita.clientName}, ${diaLargo(cita.appointmentDate).toLowerCase()} a las ${horaCorta(cita.startTime)}.${era && !era.clientId ? " Acuérdate de avisarle." : ""}`);
        } catch (error) {
            // Alguien se ha adelantado: se vuelven a pedir las libres
            await cargarHoras();
            porId("cita-horas-error").textContent = explicarError(error, "panel");
        }
    }, porId("cita-guardar"));
}

/** hecho(cita, mensaje) se llama cuando ya está guardada. */
export function prepararCita(hecho) {
    alGuardar = hecho;
    formulario.addEventListener("submit", guardar);
    for (const campo of [servicio, profesional, fecha]) {
        campo.addEventListener("change", cargarHoras);
    }
    // Si ya ha venido antes, su teléfono se pone solo
    cliente.addEventListener("change", () => {
        const conocido = conocidos.find(({ nombre }) => nombre === cliente.value.trim());
        telefono.value ||= conocido?.telefono ?? "";
    });
    porId("cita-cerrar").addEventListener("click", () => {
        cerrarCita();
        volverA?.focus();
    });
}
