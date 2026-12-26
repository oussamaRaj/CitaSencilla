// Reserva una cita (?negocio=7), repite una anterior (?negocio=7&servicio=3&profesional=2)
// o cambia la hora de una que ya existe (?negocio=7&cita=15)
import { cambiarCita, crearCita, obtenerCierres, obtenerCita, obtenerHorario, obtenerHorasLibres, obtenerNegocio, obtenerProfesionales, obtenerServicio, obtenerServicios } from "./api.js";
import { botonCalendario } from "./calendario.js";
import { aTexto, diaLargo, diaSemanaApi, diaSemanaCorto, horaCorta } from "./dates.js";
import { aparecer, conTransicion, crear, crearBoton, describirCita, enlacesNegocio, exigirSesion, explicarError, precio } from "./page.js";

const DIAS_VISIBLES = 14;
// Hasta dónde se puede reservar: 6 meses
const DIAS_MAXIMOS = 180;

const parametros = new URLSearchParams(location.search);
const negocioId = Number(parametros.get("negocio"));
const citaId = Number(parametros.get("cita"));

const sesion = exigirSesion("negocios");

const porId = (id) => document.getElementById(id);
const boton = porId("enviar");
const aviso = porId("aviso");

let negocio;
let citaActual = null;    // La que se cambia
let servicios = [];
let servicio;
let profesional = null;   // null: le da igual quién le atienda
let dia;
let hora;
let consulta = 0;

function mostrarAviso(mensaje) {
    aviso.textContent = mensaje;
    aviso.hidden = !mensaje;
}

function pintarResumen() {
    // En el móvil el resumen aparece al elegir la hora, para no tapar las opciones
    porId("resumen").classList.toggle("sin-hora", !hora);
    porId("resumen-fecha").textContent = dia ? diaLargo(dia) + (hora ? `, ${horaCorta(hora)}` : "") : "Elige un día";
    porId("resumen-servicio").textContent = `${servicio.name}, ${servicio.durationMinutes} min${profesional ? `, con ${profesional.name}` : ""}`;
    porId("resumen-precio").textContent = precio(servicio.price);
    boton.disabled = !hora;
    boton.textContent = !hora ? "Elige una hora" : citaId ? "Guardar nueva hora" : "Confirmar reserva";
}

function marcar(grupo, elegido) {
    for (const opcion of grupo.querySelectorAll("button")) {
        opcion.setAttribute("aria-pressed", String(opcion === elegido));
    }
}

// Las horas van en dos grupos: antes y después de las 14:00
function pintarHoras(libres) {
    const grupos = [["Mañana", libres.filter((libre) => libre < "14:00")], ["Tarde", libres.filter((libre) => libre >= "14:00")]];

    porId("horas").replaceChildren(...grupos.filter(([, horas]) => horas.length).map(([titulo, horas]) =>
        crear("div", { role: "group", "aria-label": titulo },
            crear("h3", { texto: titulo }),
            crear("div", { clase: "horas-grupo" }, ...horas.map((libre) => {
                const opcion = crearBoton(horaCorta(libre), "opcion", () => {
                    hora = libre;
                    mostrarAviso("");
                    marcar(porId("horas"), opcion);
                    pintarResumen();
                });
                opcion.setAttribute("aria-pressed", "false");
                return opcion;
            }))
        )));
}

function ocuparHoras(buscando) {
    porId("horas").setAttribute("aria-busy", String(buscando));
    porId("horas").inert = buscando;
}

// Con buscarOtroDia, si el día elegido está lleno se pasa al siguiente que abre
async function cargarHoras(buscarOtroDia = false) {
    // Si se cambia de día deprisa, solo cuenta la última consulta
    const esta = ++consulta;
    const estado = porId("estado-horas");

    hora = undefined;
    marcar(porId("horas"), null);
    ocuparHoras(true);
    // Si ya había horas, se quedan apagadas para que la página no salte
    estado.hidden = porId("horas").childElementCount > 0;
    estado.textContent = "Buscando horas libres…";
    pintarResumen();

    try {
        const libres = (await obtenerHorasLibres(negocioId, servicio.id, dia, profesional?.id, citaId))
            // La hora que ya tiene no es un cambio
            .filter((texto) => dia !== citaActual?.appointmentDate || texto !== citaActual.startTime);
        if (esta !== consulta) {
            return;
        }

        const siguiente = porId("dias").querySelector("[aria-pressed=true] ~ button:not(:disabled)");
        if (buscarOtroDia && !libres.length && siguiente) {
            dia = siguiente.dataset.dia;
            marcar(porId("dias"), siguiente);
            await cargarHoras(true);
            return;
        }

        estado.hidden = libres.length > 0;
        estado.textContent = "No quedan horas libres este día. Prueba con otro.";
        pintarHoras(libres);
        ocuparHoras(false);
    } catch (error) {
        if (esta === consulta) {
            porId("horas").replaceChildren();
            ocuparHoras(false);
            estado.hidden = false;
            estado.textContent = explicarError(error, "negocios");
        }
    }
}

function pintarContacto() {
    porId("contacto").replaceChildren(...enlacesNegocio(negocio.address, negocio.phone));
    porId("denunciar").firstElementChild.href = `contacto.html?asunto=denuncia&negocio=${negocioId}`;
    porId("denunciar").hidden = false;
}

function pintarServicios() {
    porId("servicios").replaceChildren(...servicios.map((opcion) => {
        const fila = crearBoton("", "servicio", () => {
            servicio = opcion;
            marcar(porId("servicios"), fila);
            if (dia) {
                cargarHoras();
            } else {
                pintarResumen();
            }
        });
        fila.setAttribute("aria-pressed", String(opcion === servicio));
        fila.append(
            crear("span", {}, opcion.name, ...(opcion.description ? [crear("span", { clase: "servicio-detalle", texto: opcion.description })] : [])),
            crear("span", { clase: "servicio-minutos", texto: `${opcion.durationMinutes} min` }),
            crear("span", { texto: precio(opcion.price) })
        );
        return fila;
    }));
}

// Con un solo profesional no hay nada que elegir
function pintarProfesionales(equipo) {
    porId("paso-profesional").hidden = Boolean(citaId) || equipo.length < 2;
    porId("profesionales").replaceChildren(...[null, ...equipo].map((persona) => {
        const opcion = crearBoton(persona?.name ?? "Me da igual", "opcion", () => {
            profesional = persona;
            marcar(porId("profesionales"), opcion);
            cargarHoras();
        });
        opcion.setAttribute("aria-pressed", String(persona === profesional));
        return opcion;
    }));
}

// Devuelve false si no abre ningún día en los próximos 6 meses
function pintarDias(horario, cierres) {
    const abiertos = new Set(horario.map((tramo) => tramo.dayOfWeek));
    const hoy = new Date();
    const enDias = (cantidad) => new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() + cantidad);
    const abre = (fecha) => abiertos.has(diaSemanaApi(fecha))
        && !cierres.some(({ firstDay, lastDay }) => aTexto(fecha) >= firstDay && aTexto(fecha) <= lastDay);

    const primero = Array.from({ length: DIAS_MAXIMOS }, (_, i) => i).find((i) => abre(enDias(i)));
    if (primero === undefined) {
        return false;
    }
    // De vacaciones más de dos semanas: se empieza por el día que vuelve
    const inicio = primero < DIAS_VISIBLES ? 0 : primero;
    porId("vuelve").hidden = inicio === 0;
    porId("vuelve").textContent = `Está cerrado. Vuelve el ${diaLargo(aTexto(enDias(primero))).toLowerCase()}.`;

    porId("dias").replaceChildren(...Array.from({ length: DIAS_VISIBLES }, (_, i) => {
        const fecha = enDias(inicio + i);
        const texto = aTexto(fecha);
        const abierto = abre(fecha);

        const opcion = crearBoton("", "opcion", () => {
            dia = texto;
            marcar(porId("dias"), opcion);
            cargarHoras();
        });
        opcion.append(diaSemanaCorto(fecha), crear("b", { texto: fecha.getDate() }));
        opcion.setAttribute("aria-label", diaLargo(texto) + (abierto ? "" : ", cerrado"));
        opcion.disabled = !abierto;
        opcion.dataset.dia = texto;

        if (abierto && !dia) {
            dia = texto;
        }
        opcion.setAttribute("aria-pressed", String(texto === dia));
        return opcion;
    }));
    return true;
}

async function enviar() {
    boton.disabled = true;
    boton.textContent = "Guardando…";
    mostrarAviso("");

    try {
        const cita = citaId
            ? await cambiarCita(citaId, dia, hora)
            : await crearCita(negocioId, servicio.id, dia, hora, profesional?.id);

        porId("hecho-titulo").textContent = citaId ? "Hora cambiada" : "Cita reservada";
        porId("hecho-fecha").textContent = `${diaLargo(cita.appointmentDate)}, ${horaCorta(cita.startTime)}`;
        porId("hecho-datos").textContent = describirCita(cita);
        porId("hecho-espera").hidden = cita.status !== "PENDING";
        porId("hecho-calendario").replaceChildren(botonCalendario(cita));
        // El administrador vuelve a donde estaba arreglando la cita
        if (sesion.rol === "ADMIN" && citaId) {
            porId("hecho-espera").hidden = true;
            porId("hecho-opciones").replaceChildren(crear("a", { clase: "boton", href: "admin.html#citas", texto: "Volver a Administración" }));
        }
        await conTransicion(() => {
            porId("reserva").hidden = true;
            porId("hecho").hidden = false;
            scrollTo(0, 0);
        });
        porId("hecho-titulo").focus();
    } catch (error) {
        const mensaje = explicarError(error, "negocios");
        // Alguien se ha adelantado o la hora ya no vale: se vuelven a pedir las libres
        if (error.estado === 400 || error.estado === 409) {
            await cargarHoras();
        }
        mostrarAviso(mensaje);
        pintarResumen();
    }
}

async function cargar() {
    const estado = porId("estado");

    if (!negocioId) {
        location.replace("negocios.html");
        return;
    }

    try {
        const [datos, lista, horario, equipo, cierres, cita] = await Promise.all([
            obtenerNegocio(negocioId),
            obtenerServicios(negocioId),
            obtenerHorario(negocioId),
            obtenerProfesionales(negocioId),
            obtenerCierres(negocioId),
            citaId ? obtenerCita(citaId) : null
        ]);
        negocio = datos;
        citaActual = cita;
        servicios = lista;
        const buscado = cita?.offeredServiceId ?? Number(parametros.get("servicio"));
        // Si al repetir una cita ese servicio ya no existe, se empieza por el primero
        servicio = lista.find((opcion) => opcion.id === buscado) ?? (cita ? await obtenerServicio(buscado) : lista[0]);

        // Las citas que ya existen sí se pueden cambiar
        if (!cita && !negocio.acceptsBookings) {
            estado.textContent = `${negocio.name} no acepta reservas nuevas en este momento.`;
            return;
        }

        if (!servicio || !horario.length) {
            estado.textContent = `${negocio.name} todavía no tiene horas para reservar.`;
            return;
        }

        document.title = `${negocio.name} | CitaSencilla`;
        porId("negocio").textContent = negocio.name;
        porId("descripcion").textContent = negocio.description ?? "";
        pintarContacto();
        porId("paso-servicio").hidden = Boolean(cita);
        // Una cita que ya existe se queda con su profesional
        const quien = cita ? cita.professionalId : equipo.length > 1 && Number(parametros.get("profesional"));
        profesional = equipo.find((persona) => persona.id === quien) ?? null;
        pintarServicios();
        pintarProfesionales(equipo);
        // Al cambiar una cita se empieza por su día, si está entre los que se muestran
        const hoy = new Date();
        const ultimo = aTexto(new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() + DIAS_VISIBLES - 1));
        const cerrado = ({ firstDay, lastDay }) => cita.appointmentDate >= firstDay && cita.appointmentDate <= lastDay;
        if (cita && cita.appointmentDate >= aTexto(hoy) && cita.appointmentDate <= ultimo && !cierres.some(cerrado)) {
            dia = cita.appointmentDate;
        }
        if (!pintarDias(horario, cierres)) {
            estado.textContent = `${negocio.name} está cerrado los próximos meses.`;
            return;
        }
        estado.hidden = true;
        porId("reserva").hidden = false;
        aparecer(porId("reserva"));
        await cargarHoras(!cita);
    } catch (error) {
        estado.textContent = explicarError(error, "negocios");
    }
}

boton.addEventListener("click", enviar);

if (sesion) {
    cargar();
}
