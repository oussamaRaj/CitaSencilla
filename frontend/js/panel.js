// Panel del dueño: agenda, servicios y horario de un negocio
import {
    cambiarProfesional, cancelarCita, completarCita, confirmarCita, crearProfesional, marcarNoVino, obtenerCitasDelNegocio,
    obtenerMisNegocios, obtenerNegocio, obtenerProfesionales, obtenerSuscripcion, quitarProfesional,
    activarSuscripcion, actualizarSuscripcion, gestionarSuscripcion
} from "./api.js";
import { aFecha, aTexto, diaConAno, diaLargo, diaSemanaCorto, horaCorta } from "./dates.js";
import { mostrarAviso, mostrarErrores } from "./forms.js";
import { aparecer, conTransicion, crear, crearBoton, exigirSesion, explicarError, precio } from "./page.js";
import { abrirCita, cerrarCita, prepararCita } from "./panel-cita.js";
import { cargarCierres, estaCerrado } from "./panel-cierres.js";
import { agruparClientes, enlaceTelefono, pintarClientes } from "./panel-clientes.js";
import { pintarDatos } from "./panel-datos.js";
import { cabeEnHorario, cargarHorario, guardarHorario, revisarHorario } from "./panel-horario.js";
import { cargarServicios, cerrarServicio, prepararServicios } from "./panel-servicios.js";

const ESTADOS = {
    PENDING: "Por confirmar",
    CONFIRMED: "Confirmada",
    CANCELLED: "Cancelada",
    COMPLETED: "Atendida",
    NO_SHOW: "No vino"
};

const DIAS_DE_AVISO = 7;

const porId = (id) => document.getElementById(id);
const sesion = exigirSesion("panel");
const esAdmin = sesion?.rol === "ADMIN";

let negocio;
let citas = [];
let servicios = [];
let equipo = [];
let servicioEditado = null;
let dia = aTexto(new Date());
let primerDia = dia;

const cuando = (cita) => aFecha(cita.appointmentDate, cita.startTime);
const abierta = (cita) => cita.status === "PENDING" || cita.status === "CONFIRMED";
const horas = (cita) => `${horaCorta(cita.startTime)} a ${horaCorta(cita.endTime)}`;

function sumarDias(texto, cantidad) {
    const fecha = aFecha(texto);
    fecha.setDate(fecha.getDate() + cantidad);
    return aTexto(fecha);
}

// Hace una operación y, si falla, enseña el motivo. Devuelve true si ha ido bien.
async function intentar(accion, mensajes = {}) {
    mostrarAviso("");
    try {
        await accion();
        return true;
    } catch (error) {
        mostrarAviso(mensajes[error.estado] ?? explicarError(error, "panel"));
        porId("aviso").scrollIntoView({ block: "center" });
        return false;
    }
}

/* Agenda */

async function cargarCitas(conMovimiento = false) {
    citas = (await obtenerCitasDelNegocio(negocio.id)).sort((a, b) => cuando(a) - cuando(b));
    const pintar = () => {
        pintarAgenda();
        mostrarClientes();
    };
    await (conMovimiento ? conTransicion(pintar) : pintar());
}

function botonCita(texto, clase, accion) {
    return crearBoton(texto, clase, async (evento) => {
        evento.currentTarget.disabled = true;
        await intentar(accion);
        // También si falla: puede que el cliente la haya cambiado mientras tanto
        await intentarSinTaparAviso(() => cargarCitas(true));
    });
}

async function intentarSinTaparAviso(accion) {
    try {
        await accion();
    } catch (error) {
        mostrarAviso(explicarError(error, "panel"));
    }
}

function crearFilaCita(cita) {
    const fila = crear("li", { clase: "agenda-fila", "data-estado": cita.status },
        crear("time", { texto: horas(cita) }),
        crear("div", {},
            crear("b", { texto: cita.clientName }),
            crear("span", { texto: `${cita.offeredServiceName}${cita.professionalName ? ` con ${cita.professionalName}` : ""}` }),
            ...enlaceTelefono(cita.clientPhone)
        ),
        crear("span", { clase: "etiqueta", "data-estado": cita.status, texto: ESTADOS[cita.status] })
    );

    // Al confirmar o cancelar, las demás citas se deslizan a su sitio
    fila.style.viewTransitionName = `cita-${cita.id}`;

    if (cita.status === "CANCELLED") {
        return fila;
    }

    const acciones = crear("div", { clase: "opciones" });
    // Es fácil pulsar el botón que no era: se puede corregir
    if (cita.status === "COMPLETED") {
        acciones.append(botonCita("Corregir: no vino", "boton-texto", () => marcarNoVino(cita.id)));
    } else if (cita.status === "NO_SHOW") {
        acciones.append(botonCita("Corregir: sí vino", "boton-texto", () => completarCita(cita.id)));
    } else if (cuando(cita) <= new Date()) {
        acciones.append(
            botonCita("Marcar como atendida", "boton", () => completarCita(cita.id)),
            botonCita("No vino", "boton boton-claro", () => marcarNoVino(cita.id)));
    }
    // Lo que ya ha empezado ni se cambia ni se cancela
    if (!abierta(cita) || cuando(cita) <= new Date()) {
        fila.append(acciones);
        return fila;
    }

    if (cita.status === "PENDING") {
        acciones.append(botonCita("Confirmar", "boton", () => confirmarCita(cita.id)));
    }
    if (negocio.status === "APPROVED") {
        acciones.append(crearBoton("Cambiar hora", "boton boton-claro", () => abrirCita({ negocio, servicios, equipo, clientes: [], cita })));
    }

    const cancelar = crearBoton("Cancelar", "boton boton-claro boton-peligro", () => {
        const pregunta = crear("div", { clase: "confirmar", role: "alert" },
            crear("p", { texto: `¿Cancelar la cita de ${cita.clientName}? ${cita.clientId ? "Le avisaremos por correo." : "No tiene cuenta: avísale tú."}` }),
            botonCita("Sí, cancelar", "boton boton-si", () => cancelarCita(cita.id)),
            crearBoton("Mantener cita", "boton boton-claro", () => {
                pregunta.remove();
                acciones.hidden = false;
                cancelar.focus();
            })
        );
        acciones.hidden = true;
        fila.append(pregunta);
    });
    acciones.append(cancelar);
    fila.append(acciones);
    return fila;
}

function pintarDias() {
    porId("dias").replaceChildren(...Array.from({ length: 7 }, (_, i) => {
        const texto = sumarDias(primerDia, i);
        const fecha = aFecha(texto);
        const boton = crearBoton("", "opcion", () => {
            dia = texto;
            pintarAgenda();
        });
        boton.append(diaSemanaCorto(fecha), crear("b", { texto: fecha.getDate() }));
        boton.setAttribute("aria-label", diaLargo(texto));
        boton.setAttribute("aria-pressed", String(texto === dia));
        return boton;
    }));
}

function pintarAgenda() {
    const delDia = citas.filter((cita) => cita.appointmentDate === dia);
    const activas = delDia.filter((cita) => cita.status !== "CANCELLED").length;
    const pendientes = citas.filter((cita) => cita.status === "PENDING" && cuando(cita) > new Date());

    pintarDias();
    porId("agenda-dia").textContent = diaLargo(dia);
    porId("agenda-resumen").textContent = `${estaCerrado(dia) ? "Día cerrado. " : ""}${activas === 1 ? "1 cita" : `${activas} citas`}`;
    porId("citas").replaceChildren(...(delDia.length
        ? delDia.map(crearFilaCita)
        : [crear("li", { clase: "suave", texto: "No hay citas este día." })]));

    porId("por-confirmar").replaceChildren(...(pendientes.length
        ? pendientes.map((cita) => crear("li", {},
            crear("div", {},
                crear("b", { texto: cita.clientName }),
                crear("span", { texto: `${diaLargo(cita.appointmentDate)}, ${horaCorta(cita.startTime)}` })
            ),
            botonCita("Confirmar", "boton", () => confirmarCita(cita.id))
        ))
        : [crear("li", { texto: "No tienes citas pendientes." })]));
}

function moverSemana(cantidad) {
    primerDia = sumarDias(primerDia, cantidad);
    dia = primerDia;
    pintarAgenda();
}

// cliente: si se sabe para quién es
function abrirNuevaCita(cliente) {
    if (!negocio.acceptsBookings) {
        mostrarAviso("Para añadir citas nuevas, activa tu suscripción en «Suscripción».");
        return;
    }
    if (!servicios.length) {
        mostrarAviso("Añade antes un servicio en «Servicios».");
        return;
    }
    abrirCita({ negocio, servicios, equipo, clientes: agruparClientes(citas), dia, cliente });
}

// Se enseña el día en el que ha quedado la cita
async function trasGuardarCita(cita, mensaje) {
    dia = cita.appointmentDate;
    if (dia < primerDia || dia > sumarDias(primerDia, 6)) {
        primerDia = dia;
    }
    await intentarSinTaparAviso(() => cargarCitas());
    mostrarAviso(mensaje, true);
    porId("aviso").scrollIntoView({ block: "center" });
}

/* Clientes y servicios */

const mostrarClientes = () => pintarClientes(citas, negocio.acceptsBookings ? anadirCitaA : null);

// Desde su historial: ya con su nombre y su teléfono
function anadirCitaA(cliente) {
    abrirVista("agenda");
    abrirNuevaCita(cliente);
}

async function cargarListaServicios() {
    servicios = await cargarServicios(negocio.id);
}

/* Horario */

async function alGuardarHorario(evento) {
    const boton = evento.currentTarget;
    if (!revisarHorario()) {
        return;
    }
    boton.disabled = true;
    const guardado = await intentar(guardarHorario);
    boton.disabled = false;
    if (guardado) {
        await avisarSiQuedanFuera("Horario guardado.", "fuera de ese horario", (cita) => !cabeEnHorario(cita));
    }
}

const MAX_NOMBRADAS = 3;

// Las citas que ya había no se cancelan solas: se le dice cuáles son para que decida
async function avisarSiQuedanFuera(hecho, donde, quedaFuera) {
    await intentarSinTaparAviso(() => cargarCitas());
    const fuera = citas.filter((cita) => abierta(cita) && cuando(cita) > new Date() && quedaFuera(cita));
    const nombradas = fuera.slice(0, MAX_NOMBRADAS)
        .map((cita) => `${cita.clientName}, ${diaLargo(cita.appointmentDate).toLowerCase()} a las ${horaCorta(cita.startTime)}`).join("; ");
    const resto = fuera.length > MAX_NOMBRADAS ? ` y ${fuera.length - MAX_NOMBRADAS} más` : "";

    mostrarAviso(!fuera.length ? hecho
        : `${hecho} Tienes ${fuera.length === 1 ? "1 cita" : `${fuera.length} citas`} ${donde}: ${nombradas}${resto}. ${fuera.length === 1 ? "Sigue en pie: si no puedes atenderla, cámbiala o cancélala" : "Siguen en pie: si no puedes atenderlas, cámbialas o cancélalas"} en «Agenda».`, true);
    porId("aviso").scrollIntoView({ block: "center" });
}

/* Días cerrados */

function trasCerrar(cierre, texto) {
    if (!cierre) {
        pintarAgenda();
        mostrarAviso("Cierre quitado. Ya se puede reservar esos días.", true);
        return;
    }
    return avisarSiQuedanFuera(`Cerrado: ${texto[0].toLowerCase()}${texto.slice(1)}.`, "en esas fechas",
        ({ appointmentDate }) => appointmentDate >= cierre.firstDay && appointmentDate <= cierre.lastDay);
}

/* Equipo */

async function cargarEquipo() {
    equipo = await obtenerProfesionales(negocio.id);

    porId("equipo-ayuda").textContent = equipo.length
        ? "Cada profesional atiende una cita a la vez, con el horario de arriba."
        : "Si trabajáis varias personas, añádelas aquí, tú incluido. Así podréis atender varias citas a la vez.";
    porId("lista-equipo").replaceChildren(...equipo.map(crearPersona));
}

function crearPersona(persona) {
    const nombre = crear("b", { clase: "cita-datos", texto: persona.name });
    const acciones = crear("div", { clase: "opciones" });
    const fila = crear("li", { clase: "cita" }, nombre, acciones);

    const cambiar = crearBoton("Cambiar nombre", "boton-texto", () => {
        const campo = crear("input", { type: "text", maxlength: "100", value: persona.name, "aria-label": "Nombre del profesional" });
        const formulario = crear("form", { clase: "cambiar-nombre" },
            campo, crear("button", { type: "submit", clase: "boton", texto: "Guardar" }));
        formulario.addEventListener("submit", async (evento) => {
            evento.preventDefault();
            await intentar(async () => {
                await cambiarProfesional(persona.id, campo.value.trim());
                await Promise.all([cargarEquipo(), cargarCitas()]);
            });
        });
        fila.replaceChildren(formulario);
        campo.focus();
    });
    cambiar.setAttribute("aria-label", `Cambiar nombre de ${persona.name}`);

    const quitar = crearBoton("Quitar", "boton-texto boton-peligro", async () => {
        if (quitar.textContent !== "Sí, quitar") {
            quitar.textContent = "Sí, quitar";
            return;
        }
        await intentar(async () => {
            await quitarProfesional(persona.id);
            await cargarEquipo();
        });
    });
    acciones.append(cambiar, quitar);
    return fila;
}

async function anadirPersona(evento) {
    evento.preventDefault();
    const formulario = evento.currentTarget;
    const nombre = formulario.persona.value.trim();

    if (!mostrarErrores({ persona: nombre ? "" : "Escribe el nombre del profesional." })) {
        return;
    }
    const boton = formulario.querySelector("button");
    boton.disabled = true;
    await intentar(async () => {
        await crearProfesional(negocio.id, nombre);
        formulario.reset();
        // El primero se queda con las citas que ya había
        await Promise.all([cargarEquipo(), cargarCitas()]);
    });
    boton.disabled = false;
}

/* Suscripción */

const quedan = (dias) => dias === 0 ? "Termina hoy." : dias === 1 ? "Queda 1 día." : `Quedan ${dias} días.`;

// Con menos días de prueba, Stripe no permite retrasar el primer cobro
const DIAS_PARA_RETRASAR = 3;

function describirPlan({ status, billing, endsOn, daysLeft, renewsOn }) {
    const fin = diaConAno(endsOn);

    if (billing === "PAST_DUE") {
        return ["No hemos podido cobrar la suscripción", `Revisa tu tarjeta antes del ${fin} para seguir recibiendo reservas.`];
    }
    if (billing === "CANCELLING") {
        return ["Te has dado de baja", `Recibes reservas hasta el ${fin}. No te cobraremos más.`];
    }
    if (billing === "RENEWING") {
        return status === "TRIAL"
            ? ["Suscripción activada", `Sigues en tu mes gratis. El primer cobro será el ${diaConAno(renewsOn)}.`]
            : ["Tu suscripción está activa", `Se renueva el ${diaConAno(renewsOn)}.`];
    }
    return {
        TRIAL: ["Estás en tu mes gratis", `Dura hasta el ${fin}. ${quedan(daysLeft)}`],
        ACTIVE: ["Tu suscripción está activa", `Pagada hasta el ${fin}.`],
        EXPIRED: ["Tu suscripción ha terminado", `Terminó el ${fin}. No recibes reservas nuevas, pero conservas tu agenda, tus clientes y tus datos.`]
    }[status];
}

// Devuelve el aviso que hay que enseñar al abrir el panel, si hace falta alguno
async function cargarSuscripcion(volviendo) {
    // Al volver de Stripe se pregunta allí cómo ha quedado. Si no contesta, el panel se abre igual
    const suscripcion = volviendo
        ? await actualizarSuscripcion(negocio.id).catch(() => obtenerSuscripcion(negocio.id))
        : await obtenerSuscripcion(negocio.id);
    const { status, billing, endsOn, daysLeft } = suscripcion;
    // Sin cobro no hay nada que enseñar: el apartado ni aparece
    porId("pestanas").querySelector("[data-vista=suscripcion]").hidden = status === "FREE";
    if (status === "FREE") {
        return "";
    }
    const [titulo, detalle] = describirPlan(suscripcion);
    const sinActivar = billing === "NONE";
    const cobroMasTarde = status === "TRIAL" && daysLeft >= DIAS_PARA_RETRASAR;

    porId("plan-titulo").textContent = titulo;
    porId("plan-detalle").textContent = detalle;
    porId("plan-precio").replaceChildren(crear("b", { texto: "10 €" }), " al mes + IVA ", crear("span", { clase: "suave", texto: "(12,10 € en total)" }));
    porId("plan-boton").textContent = sinActivar ? "Activar la suscripción" : "Tarjeta, facturas y baja";
    porId("plan-boton").dataset.activada = sinActivar ? "" : "si";
    porId("plan-boton").onclick = () => irAStripe(sinActivar ? activarSuscripcion : gestionarSuscripcion);
    // Pagar es cosa del dueño: el administrador da tiempo gratis desde la ficha del negocio
    porId("plan-boton").hidden = esAdmin;
    porId("plan-nota").hidden = esAdmin;
    porId("plan-nota").textContent = !sinActivar
        ? "Se abre en Stripe, la empresa que gestiona los cobros."
        : `${cobroMasTarde ? `Hoy no pagas nada: el primer cobro será el ${diaConAno(endsOn)}.` : "El primer mes se cobra al activarla."} Pagas con tarjeta en la página segura de Stripe y te das de baja cuando quieras.`;

    if (billing === "PAST_DUE") {
        return `${titulo}. ${detalle}`;
    }
    if (status === "EXPIRED") {
        return `${titulo}: no recibes reservas nuevas. Tus citas y tus datos siguen aquí.`;
    }
    return status === "TRIAL" && billing !== "RENEWING" && daysLeft <= DIAS_DE_AVISO
        ? `Tu mes gratis termina el ${diaConAno(endsOn)}. ${quedan(daysLeft)}` : "";
}

async function irAStripe(pedirPagina) {
    const boton = porId("plan-boton");
    boton.disabled = true;
    try {
        location.assign((await pedirPagina(negocio.id)).url);
    } catch (error) {
        // Puede que ya se haya activado en otra pestaña: se vuelve a pintar como esté ahora
        const activadaAntes = boton.dataset.activada;
        await cargarSuscripcion().catch(() => "");
        const reciente = boton.dataset.activada && !activadaAntes;
        mostrarAviso(reciente ? "Tu suscripción ya está activada." : explicarError(error, "panel"), Boolean(reciente));
    }
    boton.disabled = false;
}

// Al volver de Stripe con el botón «Atrás», el navegador enseña la página tal y como estaba
window.addEventListener("pageshow", (evento) => {
    if (evento.persisted) {
        location.reload();
    }
});

/* General */

function abrirVista(nombre) {
    mostrarAviso("");
    cerrarCita();
    cerrarServicio();
    for (const boton of porId("pestanas").children) {
        const elegida = boton.dataset.vista === nombre;
        boton.setAttribute("aria-pressed", String(elegida));
        porId(boton.dataset.vista).hidden = !elegida;
    }
    scrollTo(0, 0);
}

async function cargar() {
    const estado = porId("estado");

    try {
        const parametros = new URLSearchParams(location.search);
        const pedido = Number(parametros.get("negocio"));
        // El administrador abre el panel de cualquier negocio, esté como esté
        const abiertos = esAdmin
            ? [await obtenerNegocio(pedido)]
            : (await obtenerMisNegocios()).filter(({ status }) => status === "APPROVED" || status === "SUSPENDED")
                // Primero los publicados. Uno suspendido se abre igual: sus citas siguen en pie
                .sort((uno, otro) => uno.status.localeCompare(otro.status));
        negocio = abiertos.find((propio) => propio.id === pedido) ?? abiertos[0];

        if (!negocio) {
            estado.replaceChildren("Todavía no tienes ningún negocio publicado. ",
                crear("a", { texto: "Dar de alta un negocio", href: "alta.html" }));
            return;
        }

        porId("como-admin").hidden = !esAdmin;
        porId("suspendido").hidden = esAdmin || negocio.status !== "SUSPENDED";
        porId("suspendido-motivo").textContent = negocio.statusReason ? `Motivo: ${negocio.statusReason}` : "";
        porId("nueva-cita").hidden = negocio.status !== "APPROVED";
        porId("volver-admin").href = `admin.html#negocio-${negocio.id}`;
        const pintarNombre = () => {
            document.title = `${negocio.name} | CitaSencilla`;
            porId("nombre-negocio").textContent = negocio.name;
            porId("mis-negocios").hidden = abiertos.length < 2;
            porId("mis-negocios").replaceChildren(...abiertos.map(({ id, name }) => {
                const boton = crearBoton(id === negocio.id ? negocio.name : name, "opcion", () => location.assign(`panel.html?negocio=${id}`));
                boton.setAttribute("aria-pressed", String(id === negocio.id));
                return boton;
            }));
        };
        pintarNombre();
        pintarDatos(negocio, (cambiado) => {
            negocio = cambiado;
            pintarNombre();
        });

        // "pago" llega al volver de Stripe: hecho, cancelado o gestion
        const pago = parametros.get("pago");
        // "ver" abre un apartado concreto: panel.html?ver=horario
        const ver = parametros.get("ver");
        const [avisoSuscripcion] = await Promise.all([
            cargarSuscripcion(!esAdmin && (pago || ver === "suscripcion")), cargarCitas(), cargarListaServicios(), cargarHorario(negocio.id), cargarEquipo(),
            cargarCierres(negocio.id, intentar, trasCerrar)
        ]);
        // Las citas y los cierres llegan a la vez: se vuelve a pintar con todo
        pintarAgenda();
        estado.hidden = true;
        porId("pestanas").hidden = false;
        aparecer(...document.querySelectorAll(".vista"));

        // Sin servicios u horario nadie puede reservar: se empieza por lo que falta
        const sinHorario = !porId("lista-horario").querySelector(":checked");
        const pedida = [...porId("pestanas").children].find((boton) => boton.dataset.vista === ver && !boton.hidden);
        abrirVista(pedida?.dataset.vista ?? (!servicios.length ? "servicios" : sinHorario ? "horario" : "agenda"));
        if (!servicios.length) {
            mostrarAviso("Añade tu primer servicio y después tu horario. Hasta entonces no podrán reservarte.", true);
        } else if (sinHorario) {
            mostrarAviso("Marca los días que abres. Hasta entonces no podrán reservarte.", true);
        }
        // Es lo más urgente, así que sustituye a los anteriores
        if (avisoSuscripcion) {
            mostrarAviso(avisoSuscripcion);
        }
        if (pago) {
            abrirVista("suscripcion");
            // Sin esto, al recargar volvería a salir el mensaje
            history.replaceState(null, "", `panel.html?negocio=${negocio.id}`);
            if (pago === "hecho" && porId("plan-boton").dataset.activada) {
                mostrarAviso("Gracias. Tu suscripción está activada.", true);
            }
        }
    } catch (error) {
        estado.textContent = explicarError(error, "panel");
    }
}

for (const boton of porId("pestanas").children) {
    boton.addEventListener("click", () => {
        conTransicion(() => abrirVista(boton.dataset.vista));
        // Puede haber cambiado algo en Stripe desde que se abrió el panel
        if (boton.dataset.vista === "suscripcion" && !esAdmin) {
            cargarSuscripcion(true).catch(() => "");
        }
    });
}
porId("semana-anterior").addEventListener("click", () => moverSemana(-7));
porId("semana-siguiente").addEventListener("click", () => moverSemana(7));
porId("buscar-cliente").addEventListener("input", mostrarClientes);
porId("nueva-cita").addEventListener("click", () => abrirNuevaCita());
prepararCita(trasGuardarCita);
prepararServicios(cargarListaServicios);
porId("formulario-equipo").addEventListener("submit", anadirPersona);
porId("guardar-horario").addEventListener("click", alGuardarHorario);
porId("deshacer-horario").addEventListener("click", () => intentar(() => cargarHorario(negocio.id)));

if (sesion) {
    cargar();
}
