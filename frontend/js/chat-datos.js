// Respuestas del chat con datos reales: citas, negocios, horarios, precios y horas libres.
// Usa los mismos permisos que el resto de la web: cada persona solo puede preguntar por lo suyo.
import {
    obtenerCierres, obtenerCitasDe, obtenerCitasDelNegocio, obtenerHorario, obtenerHorasLibres, obtenerMisNegocios,
    obtenerNegocios, obtenerNegociosAdmin, obtenerServicios, obtenerSuscripcion
} from "./api.js";
import { limpiar, responder } from "./chat-respuestas.js";
import { aFecha, aTexto, diaConAno, diaLargo, diaSemanaApi, horaCorta } from "./dates.js";
import { describirCita, precio, simplificar, TIPOS } from "./page.js";

const DIAS = ["domingo", "lunes", "martes", "miercoles", "jueves", "viernes", "sabado"];
const NOMBRES_DIA = {
    MONDAY: "Lunes", TUESDAY: "Martes", WEDNESDAY: "Miércoles", THURSDAY: "Jueves",
    FRIDAY: "Viernes", SATURDAY: "Sábado", SUNDAY: "Domingo"
};
const ESTADOS = { PENDING: "Pendiente de confirmar", CONFIRMED: "Confirmada" };

// Palabras con las que se busca cada tipo de negocio
const PALABRAS_TIPO = {
    BARBERSHOP: /\b(barber\w*|barba|afeit\w*)\b/,
    HAIR_SALON: /\b(peluquer\w*|pelo|mechas|tinte|peinad\w*)\b/,
    BEAUTY: /\b(manicura|pedicura|estetica|cejas|pestanas|depila\w*)\b/,
    WELLNESS: /\b(masaj\w*|relajante|spa|fisio\w*)\b/,
    PERSONAL_TRAINING: /\b(entrena\w*|gimnasio|fitness)\b/
};
// En un nombre, estas palabras no dicen de qué negocio se habla
const GENERICAS = /^(peluquer|barber|estetic|estudio|centro|salon|taller|clinica|gimnasio|belleza|unas|manos|local|para|casa|club)/;

const HORARIO = /\b(abre\w*|abri\w*|abierto|cierra\w*|cerrad\w*|horario|a que hora)\b/;
const PRECIOS = /\b(cuesta\w*|precio\w*|vale|cuanto|servicios?|tarifas?)\b/;
const CONTACTO = /\b(telefono|llamar|direccion|donde esta|donde queda|como llego|ubicacion)\b/;
const LIBRES = /\b(hueco\w*|libres?|disponib\w*|cita para|hora para|citas? (hoy|manana|el))\b/;
const BUSCAR = /\b(busco|buscar|quiero|quisiera|necesito|donde|hay|conoces|recomienda\w*|reservar|cita|cerca)\b/;
// Habla de su propio negocio, no busca uno
const PROPIO = /\b(tengo (un|una)|mi (negocio|peluqueria|barberia|local|salon|centro)|alta|abrir (un|una|mi)|registrar)\b/;

const MIS_CITAS = /\bcitas? (tengo|proximas?)\b|\b(cuando|que|cuales|cual|ver|tengo|proxim\w+|siguiente|mis)\b.*\bcitas?\b/;
const HACER_ALGO = /\b(cambi\w*|cancel\w*|anul\w*|mover|reserv\w*|pedir|coger|hacer|pag\w*|cuesta|significa|avis\w*|recuerd\w*|recordat\w*|tarde|confirm\w*|pendiente|deja|mas citas|limite|maximo)\b/;

const reservar = (negocio, texto = "Reservar") => ({ texto, pagina: `reserva.html?negocio=${negocio.id}` });

let negocios;
let ultimoNegocio = null;

const pedirNegocios = () => {
    negocios ??= obtenerNegocios().catch((error) => {
        negocios = undefined;
        throw error;
    });
    return negocios;
};

/* Fechas */

// "hoy", "mañana", "pasado mañana" o un día de la semana. null si no se dice ninguno
function leerDia(texto) {
    const hoy = new Date();
    const enDias = (cantidad) => aTexto(new Date(hoy.getFullYear(), hoy.getMonth(), hoy.getDate() + cantidad));
    if (/\bpasado manana\b/.test(texto)) {
        return enDias(2);
    }
    // "por la mañana" no es un día
    if (/\bmanana\b/.test(texto.replace(/\b(por|de) la manana\b/g, ""))) {
        return enDias(1);
    }
    if (/\bhoy\b/.test(texto)) {
        return enDias(0);
    }
    const pedido = DIAS.findIndex((dia) => new RegExp(`\\b${dia}s?\\b`).test(texto));
    return pedido < 0 ? null : enDias((pedido - hoy.getDay() + 7) % 7);
}

const cuando = (cita) => aFecha(cita.appointmentDate, cita.startTime);
const porFecha = (a, b) => cuando(a) - cuando(b);
const abierta = (cita) => cita.status === "PENDING" || cita.status === "CONFIRMED";

/* Citas del cliente */

export async function proximasCitas(clienteId) {
    const citas = (await obtenerCitasDe(clienteId))
        .filter((cita) => abierta(cita) && cuando(cita) > new Date())
        .sort(porFecha);
    return citas.slice(0, 3).map((cita) => ({
        titulo: `${diaLargo(cita.appointmentDate)}, ${horaCorta(cita.startTime)}`,
        detalle: `${describirCita(cita)}. ${ESTADOS[cita.status]}.`,
        enlaces: [
            { texto: "Cambiar hora", pagina: `reserva.html?negocio=${cita.businessId}&cita=${cita.id}` },
            { texto: "Ver o cancelar", pagina: "citas.html" }
        ]
    }));
}

async function responderMisCitas(sesion) {
    const lista = await proximasCitas(sesion.id);
    if (!lista.length) {
        return { respuesta: "No tienes ninguna cita próxima.", enlaces: [{ texto: "Reservar una", pagina: "negocios.html" }] };
    }
    return { respuesta: lista.length === 1 ? "Tienes una cita:" : "Estas son tus próximas citas:", lista };
}

/* Un negocio concreto */

function buscarNombrado(lista, texto) {
    const palabras = new Set(texto.split(" "));
    const entero = lista.find((negocio) => ` ${texto} `.includes(` ${limpiar(negocio.name)} `));
    return entero ?? lista.find((negocio) => {
        const propias = limpiar(negocio.name).split(" ").filter((palabra) => palabra.length >= 4 && !GENERICAS.test(palabra));
        return propias.length > 0 && propias.every((palabra) => palabras.has(palabra));
    });
}

const tramosDe = (horario, dia) => horario
    .filter((tramo) => tramo.dayOfWeek === dia)
    .sort((a, b) => a.openTime.localeCompare(b.openTime))
    .map((tramo) => `de ${horaCorta(tramo.openTime)} a ${horaCorta(tramo.closeTime)}`)
    .join(" y ");

async function responderHorario(negocio, texto) {
    const horario = await obtenerHorario(negocio.id);
    const dia = leerDia(texto);
    if (dia) {
        const cerrado = (await obtenerCierres(negocio.id)).some(({ firstDay, lastDay }) => dia >= firstDay && dia <= lastDay);
        const tramos = cerrado ? "" : tramosDe(horario, diaSemanaApi(aFecha(dia)));
        return {
            respuesta: tramos ? `${negocio.name} abre el ${diaLargo(dia).toLowerCase()} ${tramos}.`
                : `${negocio.name} cierra el ${diaLargo(dia).toLowerCase()}.`,
            enlaces: [reservar(negocio)]
        };
    }
    return {
        respuesta: `Horario de ${negocio.name}:`,
        lista: Object.entries(NOMBRES_DIA).map(([clave, nombre]) => ({ titulo: nombre, detalle: tramosDe(horario, clave) || "Cerrado", junto: true })),
        enlaces: [reservar(negocio)]
    };
}

// Si se nombra un servicio, solo ese
function elegirServicios(servicios, texto) {
    const nombrados = servicios.filter((servicio) =>
        limpiar(servicio.name).split(" ").some((palabra) => palabra.length >= 4 && texto.includes(palabra.slice(0, 6))));
    return nombrados.length ? nombrados : servicios;
}

async function responderPrecios(negocio, texto) {
    const servicios = await obtenerServicios(negocio.id);
    if (!servicios.length) {
        return { respuesta: `${negocio.name} todavía no ha puesto sus servicios.` };
    }
    return {
        respuesta: `En ${negocio.name}. Se paga allí, el día de la cita.`,
        lista: elegirServicios(servicios, texto).slice(0, 8).map((servicio) => ({
            titulo: servicio.name, detalle: `${precio(servicio.price)}, ${servicio.durationMinutes} min`, junto: true
        })),
        enlaces: [reservar(negocio)]
    };
}

async function responderLibres(negocio, texto) {
    const servicio = elegirServicios(await obtenerServicios(negocio.id), texto)[0];
    if (!servicio || !negocio.acceptsBookings) {
        return { respuesta: `${negocio.name} no acepta reservas en este momento.`, enlaces: contacto(negocio) };
    }
    const pedido = leerDia(texto);
    const primero = aFecha(pedido ?? aTexto(new Date()));
    // El día que pide y, si está lleno, el siguiente con sitio
    for (let i = 0; i < 7; i++) {
        const dia = aTexto(new Date(primero.getFullYear(), primero.getMonth(), primero.getDate() + i));
        const horas = await obtenerHorasLibres(negocio.id, servicio.id, dia);
        if (horas.length) {
            const lleno = pedido && i ? `El ${diaLargo(pedido).toLowerCase()} no queda nada. ` : "";
            const algunas = horas.slice(0, 6).map(horaCorta).join(", ");
            return {
                respuesta: `${lleno}Para «${servicio.name}» hay sitio el ${diaLargo(dia).toLowerCase()}: ${algunas}${horas.length > 6 ? " y más" : ""}.`,
                enlaces: [reservar(negocio)]
            };
        }
    }
    return { respuesta: `No veo horas libres en ${negocio.name} en una semana. Mira más días en su página o llámale.`, enlaces: [reservar(negocio, "Ver más días"), ...contacto(negocio)] };
}

const contacto = ({ phone, address }) => [
    ...(phone ? [{ texto: `Llamar al ${phone}`, href: `tel:${phone.replace(/[^\d+]/g, "")}` }] : []),
    ...(address ? [{ texto: "Ver en el mapa", href: `https://www.google.com/maps/search/?${new URLSearchParams({ api: 1, query: address })}` }] : [])
];

function responderNegocio(negocio, texto) {
    ultimoNegocio = negocio;
    if (LIBRES.test(texto)) {
        return responderLibres(negocio, texto);
    }
    if (HORARIO.test(texto)) {
        return responderHorario(negocio, texto);
    }
    if (PRECIOS.test(texto)) {
        return responderPrecios(negocio, texto);
    }
    if (CONTACTO.test(texto)) {
        const enlaces = contacto(negocio);
        return {
            respuesta: enlaces.length ? `${negocio.name}${negocio.address ? ` está en ${negocio.address}` : ""}.` : `${negocio.name} no ha puesto su dirección ni su teléfono.`,
            enlaces
        };
    }
    // "Un tinte el viernes en Nuria": quiere ir ese día
    return leerDia(texto) ? responderLibres(negocio, texto) : null;
}

const ficha = (negocio) => ({
    titulo: negocio.name,
    detalle: [TIPOS[negocio.type] ?? TIPOS.OTHER, negocio.address].filter(Boolean).join(". "),
    enlaces: [reservar(negocio)]
});

async function responderSobreNegocios(escrito, negocioAbierto) {
    const lista = await pedirNegocios();
    const texto = limpiar(escrito, lista.flatMap((negocio) => simplificar(`${negocio.name} ${(negocio.address ?? "").split(",").at(-1)}`)
        .split(/[^a-z0-9]+/).filter((palabra) => palabra.length >= 4)));
    const pideDato = [HORARIO, PRECIOS, CONTACTO, LIBRES].some((patron) => patron.test(texto));
    const tipo = /uñas/i.test(escrito) ? "BEAUTY" : Object.keys(PALABRAS_TIPO).find((clave) => PALABRAS_TIPO[clave].test(texto));

    const nombrado = buscarNombrado(lista, texto);
    if (nombrado) {
        return responderNegocio(nombrado, texto)
            ?? { respuesta: `Esto es ${nombrado.name}. Puedes preguntarme su horario, sus precios o si tiene hueco.`, lista: [ficha(nombrado)] };
    }

    // "¿Y el sábado?" después de hablar de un negocio, o dentro de su página
    const actual = ultimoNegocio ?? lista.find((negocio) => negocio.id === negocioAbierto);
    if (actual && (pideDato || (ultimoNegocio && /^y\b/.test(texto) && leerDia(texto)))) {
        return responderNegocio(actual, pideDato ? texto : `abre ${texto}`);
    }

    const ciudad = lista.map((negocio) => limpiar((negocio.address ?? "").split(",").at(-1)))
        .find((nombre) => nombre.length >= 4 && ` ${texto} `.includes(` ${nombre} `));
    if ((tipo && BUSCAR.test(texto)) || ciudad) {
        const encontrados = lista.filter((negocio) => (!tipo || negocio.type === tipo)
            && (!ciudad || limpiar(negocio.address ?? "").endsWith(ciudad)));
        return encontrados.length
            ? { respuesta: encontrados.length === 1 ? "He encontrado este:" : "He encontrado estos:", lista: encontrados.slice(0, 4).map(ficha), enlaces: [{ texto: "Ver todos los negocios", pagina: "negocios.html" }] }
            : { respuesta: "Todavía no hay ninguno así en CitaSencilla.", enlaces: [{ texto: "Ver todos los negocios", pagina: "negocios.html" }] };
    }

    if (pideDato && /\b(abre\w*|cierra\w*|hueco\w*|cuesta un\w*|donde esta)\b/.test(texto)) {
        return { respuesta: "¿De qué negocio? Escríbeme su nombre, por ejemplo:", opciones: lista.slice(0, 3).map((negocio) => `¿A qué hora abre ${negocio.name}?`) };
    }
    return null;
}

/* Dueño */

async function responderDueno(texto) {
    const agenda = /\bcitas?\b|\bagenda\b|\bquien viene\b/.test(texto) && !/\b(cancel\w*|cambi\w*|reserv\w*|limite)\b/.test(texto);
    const porConfirmar = /\b(confirmar|pendientes?|sin confirmar)\b/.test(texto);
    const suscripcion = !/\b(cuesta|precio|pag\w*|vale|cancel\w*|activ\w*)\b/.test(texto) && /\b(cuanto|cuantos|dias|cuando)\b.*\b(queda\w*|suscripcion|mes gratis|cobr\w*|acaba|termina)\b/.test(texto);
    if (!agenda && !porConfirmar && !suscripcion) {
        return null;
    }

    const negocio = (await obtenerMisNegocios()).find((propio) => propio.status === "APPROVED");
    if (!negocio) {
        return null;
    }
    if (suscripcion) {
        const { status, endsOn, daysLeft, billing, renewsOn } = await obtenerSuscripcion(negocio.id);
        if (status === "FREE") {
            return { respuesta: "No tienes que pagar nada: CitaSencilla es gratis y tu negocio no caduca." };
        }
        const enlaces = [{ texto: "Ver mi suscripción", pagina: "panel.html?ver=suscripcion" }];
        if (status === "EXPIRED") {
            return { respuesta: `Terminó el ${diaConAno(endsOn)}. Ahora no recibes reservas nuevas.`, enlaces };
        }
        const resto = daysLeft === 1 ? "Queda 1 día" : `Quedan ${daysLeft} días`;
        return {
            respuesta: billing === "RENEWING" && renewsOn ? `Está activada. El próximo cobro es el ${diaConAno(renewsOn)}.`
                : `${status === "TRIAL" ? "Tu mes gratis" : "Tu suscripción"} dura hasta el ${diaConAno(endsOn)}. ${resto}.`,
            enlaces
        };
    }

    const enlaces = [{ texto: "Abrir mi agenda", pagina: "panel.html" }];
    const citas = (await obtenerCitasDelNegocio(negocio.id)).filter(abierta).sort(porFecha);
    const enLista = (lista, conDia) => lista.slice(0, 6).map((cita) => ({
        titulo: `${conDia ? `${diaLargo(cita.appointmentDate)}, ` : ""}${horaCorta(cita.startTime)}`,
        detalle: `${cita.clientName}, ${cita.offeredServiceName}${cita.professionalName ? ` con ${cita.professionalName}` : ""}`
    }));
    if (porConfirmar) {
        const pendientes = citas.filter((cita) => cita.status === "PENDING" && cuando(cita) > new Date());
        return pendientes.length
            ? { respuesta: pendientes.length === 1 ? "Tienes 1 cita por confirmar:" : `Tienes ${pendientes.length} citas por confirmar:`, lista: enLista(pendientes, true), enlaces }
            : { respuesta: "No tienes nada por confirmar.", enlaces };
    }
    const dia = leerDia(texto) ?? aTexto(new Date());
    const delDia = citas.filter((cita) => cita.appointmentDate === dia);
    const nombre = dia === aTexto(new Date()) ? "hoy" : `el ${diaLargo(dia).toLowerCase()}`;
    return delDia.length
        ? { respuesta: delDia.length === 1 ? `Tienes 1 cita ${nombre}:` : `Tienes ${delDia.length} citas ${nombre}:`, lista: enLista(delDia), enlaces }
        : { respuesta: `No tienes citas ${nombre}.`, enlaces };
}

async function responderAdmin(texto) {
    if (!/\b(pendientes?|solicitud\w*|revisar|aprobar)\b/.test(texto)) {
        return null;
    }
    const pendientes = (await obtenerNegociosAdmin()).filter((negocio) => negocio.status === "PENDING");
    return {
        respuesta: pendientes.length ? "Negocios que esperan tu revisión:" : "No hay solicitudes pendientes.",
        lista: pendientes.slice(0, 5).map((negocio) => ({
            titulo: negocio.name, detalle: negocio.ownerName, enlaces: [{ texto: "Revisar", pagina: `admin.html#negocio-${negocio.id}` }]
        })),
        enlaces: [{ texto: "Ir a Administración", pagina: "admin.html" }]
    };
}

/**
 * Devuelve una respuesta con datos, o null si la pregunta no va de eso.
 * negocioAbierto: el de la página en la que está, si está en una.
 */
export async function responderConDatos(escrito, sesion, negocioAbierto) {
    const texto = limpiar(escrito);
    if (!sesion) {
        if (MIS_CITAS.test(texto) && !HACER_ALGO.test(texto)) {
            return { respuesta: "Para ver tus citas, primero entra en tu cuenta.", enlaces: [{ texto: "Iniciar sesión", pagina: "login.html?ir=citas" }] };
        }
        const sobreNegocios = [HORARIO, PRECIOS, CONTACTO, LIBRES, ...Object.values(PALABRAS_TIPO), /uñas/i]
            .some((patron) => patron.test(texto) || patron.test(escrito));
        return sobreNegocios && responder(escrito).sinRespuesta
            ? {
                respuesta: "Para ver los negocios, sus horarios y sus precios, entra en tu cuenta. Es gratis.",
                enlaces: [{ texto: "Iniciar sesión", pagina: "login.html" }, { texto: "Crear una cuenta", pagina: "register.html" }]
            }
            : null;
    }
    if (sesion.rol === "ADMIN") {
        const respuesta = await responderAdmin(texto);
        if (respuesta) {
            return respuesta;
        }
    }
    if (sesion.rol === "BUSINESS_OWNER") {
        const respuesta = await responderDueno(texto);
        if (respuesta) {
            return respuesta;
        }
    } else if (MIS_CITAS.test(texto) && !HACER_ALGO.test(texto) && !LIBRES.test(texto)) {
        return responderMisCitas(sesion);
    }
    return PROPIO.test(texto) ? null : responderSobreNegocios(escrito, negocioAbierto);
}
