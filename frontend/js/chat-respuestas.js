// Lo que sabe el chat de ayuda. Para añadir una respuesta basta con otro bloque en TEMAS.
//   claves:  palabras o principios de palabra, sin tildes ni mayúsculas. Con espacio, la frase entera (vale el doble)
//   enlaces: páginas de la carpeta "pages", si ayudan a hacerlo
//   para:    quién ve la pregunta al abrir el chat
//   conCitas: enseña debajo las próximas citas de la persona
import { simplificar } from "./page.js";

export const TEMAS = [
    {
        id: "reservar",
        pregunta: "¿Cómo reservo una cita?",
        claves: ["reserv", "pedir cita", "coger cita", "hacer cita", "nueva cita", "horas libres", "hueco"],
        respuesta: "Entra en «Negocios», elige dónde quieres ir, el servicio y una hora libre, y pulsa «Confirmar reserva». Después la verás en «Mis citas».",
        enlaces: [{ texto: "Ver negocios", pagina: "negocios.html" }],
        para: ["", "CLIENTE"]
    },
    {
        id: "cambiar-cita",
        pregunta: "¿Cómo cambio o cancelo una cita?",
        claves: ["cancel", "anul", "cambiar hora", "cambiar la hora", "cambiar cita", "cambiar mi cita", "cambiar la cita", "cambiar de dia", "cambiar el dia", "otro dia", "mover", "aplaz", "no puedo ir"],
        respuesta: "En «Mis citas» cada cita tiene los botones «Cambiar hora» y «Cancelar cita». Al cancelar, la hora queda libre para otra persona.",
        conCitas: true,
        dueno: {
            respuesta: "En tu «Agenda», elige el día. Cada cita tiene los botones «Cambiar hora» y «Cancelar». Avisamos al cliente por correo, si tiene cuenta.",
            enlaces: [{ texto: "Abrir mi agenda", pagina: "panel.html" }]
        },
        enlaces: [{ texto: "Ir a mis citas", pagina: "citas.html" }],
        para: ["CLIENTE"]
    },
    {
        id: "confirmar",
        pregunta: "¿Qué significa «pendiente de confirmar»?",
        claves: ["pendiente", "confirm", "aceptad"],
        respuesta: "Que el negocio todavía no ha revisado tu cita. La hora ya está guardada para ti y nadie más puede cogerla. Cuando la acepte, verás «Confirmada» en «Mis citas».",
        enlaces: [{ texto: "Ir a mis citas", pagina: "citas.html" }],
        para: ["CLIENTE"]
    },
    {
        id: "pagar",
        pregunta: "¿Reservar cuesta algo?",
        claves: ["cuesta reservar", "reservar cuesta", "reservar es gratis", "pagar la cita", "pago la cita", "pagar el servicio", "efectivo", "tarjeta", "gratis", "pago", "pagar", "cuesta"],
        respuesta: "Reservar es gratis. El servicio lo pagas en el propio negocio, el día de tu cita. La web no te pide la tarjeta.",
        dueno: { respuesta: "CitaSencilla es gratis para tu negocio y no te pedimos tarjeta. Tus clientes te pagan a ti, en tu local." },
        para: ["", "CLIENTE"]
    },
    {
        id: "codigo",
        pregunta: "No me llega el código al correo",
        claves: ["codigo", "no me llega", "no llega", "no recibo", "spam", "verific"],
        respuesta: "Mira primero en la carpeta de spam. Puede tardar un par de minutos y caduca a los 15. Si no aparece, comprueba que el correo está bien escrito y pide otro: el anterior deja de valer.",
        para: [""]
    },
    {
        id: "clave",
        pregunta: "He olvidado mi contraseña",
        claves: ["olvid", "no recuerdo", "recuperar", "contrasena", "clave", "no puedo entrar"],
        respuesta: "Pide un código para poner una nueva: te llegará a tu correo y tiene 8 cifras. Si la recuerdas y solo quieres cambiarla, hazlo en «Ajustes», en «Acceso y seguridad».",
        enlaces: [{ texto: "Poner otra contraseña", pagina: "recuperar.html" }],
        para: [""]
    },
    {
        id: "robada",
        pregunta: "Creo que alguien ha entrado en mi cuenta",
        claves: ["me robaron", "han robado", "me han robado la cuenta", "robado la cuenta", "robaron la cuenta", "hacke", "jacke", "entrado en mi cuenta", "entra en mi cuenta", "usa mi cuenta", "no he sido yo", "no fui yo"],
        respuesta: "Pon otra contraseña ahora mismo: al hacerlo se cierra la sesión en todos los dispositivos. Si ya no puedes entrar o te han cambiado el correo, déjanos un mensaje.",
        enlaces: [{ texto: "Poner otra contraseña", pagina: "recuperar.html" }],
        soporte: true
    },
    {
        id: "bloqueo",
        pregunta: "Me dice que he hecho demasiados intentos",
        claves: ["demasiad", "intentos", "bloque"],
        respuesta: "Es una protección para que nadie adivine tu contraseña. Espera 15 minutos y vuelve a probar."
    },
    {
        id: "datos",
        pregunta: "¿Cómo cambio mi nombre, teléfono o correo?",
        claves: ["mi nombre", "cambiar nombre", "cambiar el nombre", "telefono", "movil", "cambiar correo", "cambiar el correo", "cambiar mi correo", "cambiar email", "cambiar mi email", "cambiar el email", "mis datos", "perfil"],
        respuesta: "Todo está en «Ajustes». Para cambiar el correo te enviaremos un código al nuevo.",
        enlaces: [{ texto: "Ir a Ajustes", pagina: "cuenta.html" }],
        para: ["CLIENTE"]
    },
    {
        id: "eliminar",
        pregunta: "¿Cómo elimino mi cuenta?",
        claves: ["eliminar mi cuenta", "eliminar la cuenta", "eliminar cuenta", "borrar mi cuenta", "borrar la cuenta", "borrar cuenta", "de baja", "elimin", "borr", "baja"],
        respuesta: "En «Ajustes», en «Eliminar la cuenta». Se borran tus datos y se cancelan las citas pendientes. Si tienes un negocio, escríbenos antes para darlo de baja.",
        enlaces: [{ texto: "Ir a Ajustes", pagina: "cuenta.html#eliminar" }]
    },
    {
        id: "privacidad",
        pregunta: "¿Quién ve mis datos?",
        claves: ["quien ve", "privacidad", "mis datos", "proteccion de datos"],
        respuesta: "El negocio donde reservas ve tu nombre, tu cita y tu teléfono si lo has puesto. Tu correo no se lo enseñamos.",
        enlaces: [{ texto: "Leer más sobre privacidad", pagina: "privacidad.html" }]
    },
    {
        id: "avisos",
        pregunta: "¿Me avisáis antes de la cita?",
        claves: ["avis", "recordatorio", "recordar", "notific", "whatsapp", "sms"],
        respuesta: "Sí, por correo: cuando el negocio confirma, cambia o cancela tu cita, y un recordatorio el día antes. Si no los ves, mira en la carpeta de spam."
    },
    {
        id: "alta",
        pregunta: "Quiero dar de alta mi negocio",
        claves: ["dar de alta", "alta", "tengo un negocio", "tengo una", "mi negocio", "publicar", "registrar negocio"],
        respuesta: "Crea tu cuenta, rellena los datos del negocio y lo revisamos. Cuando esté aprobado, cierra la sesión y vuelve a entrar. Tendrás tu panel para poner servicios y horario.",
        enlaces: [{ texto: "Dar de alta mi negocio", pagina: "alta.html" }],
        para: ["", "CLIENTE"]
    },
    {
        id: "precio",
        pregunta: "¿Cuánto paga un negocio?",
        claves: ["precio", "tarifa", "suscrip", "mensual", "al mes", "mes gratis", "paga un negocio", "cuesta para", "comision", "factura", "cuesta la suscripcion", "pago mi suscripcion", "pagar mi suscripcion", "pagar la suscripcion", "caduc", "vence"],
        respuesta: "Nada. CitaSencilla es gratis para los negocios, sin tarjeta y con citas, servicios y profesionales sin límite. Si algún día tiene un precio, te avisaremos al menos 30 días antes y tú decides si sigues.",
        para: ["", "BUSINESS_OWNER"]
    },
    {
        id: "servicios",
        pregunta: "¿Cómo pongo mis servicios y mi horario?",
        claves: ["servicio", "horario", "abrir", "descanso"],
        respuesta: "En tu panel tienes «Servicios», para el nombre, la duración, el precio y lo que incluye, y «Horario», para los días, las horas y el descanso. Puedes copiar las horas de un día a otros. Las horas libres se calculan solas.",
        enlaces: [{ texto: "Ir a mi panel", pagina: "panel.html" }],
        para: ["BUSINESS_OWNER"]
    },
    {
        id: "cierres",
        pregunta: "¿Cómo cierro por vacaciones o un festivo?",
        claves: ["cerrar", "cierro", "cierre", "festivo", "vacaciones", "puente", "dia libre"],
        respuesta: "En tu panel, dentro de «Horario», tienes «Días cerrados». Elige el primer día y el último y nadie podrá reservar esas fechas. Las citas que ya tengas siguen en pie: te decimos cuáles son para que las cambies o las canceles.",
        enlaces: [{ texto: "Ir a mi horario", pagina: "panel.html?ver=horario" }],
        para: ["BUSINESS_OWNER"]
    },
    {
        id: "equipo",
        pregunta: "¿Puedo añadir a mi equipo?",
        claves: ["equipo", "profesional", "emplead", "trabajador", "companer"],
        respuesta: "Sí. En tu panel, dentro de «Horario», puedes añadir profesionales. Cada uno tiene su propia agenda y el cliente elige con quién va.",
        enlaces: [{ texto: "Ir a mi panel", pagina: "panel.html" }],
        para: ["BUSINESS_OWNER"]
    },
    {
        id: "revision",
        pregunta: "¿Cuándo aprobáis mi negocio?",
        claves: ["aprobais mi negocio", "aprobar mi negocio", "aprobado mi negocio", "aprob", "revision", "revisais", "solicitud", "no sale mi negocio", "no aparece mi negocio", "no veo mi panel", "no veo el panel"],
        respuesta: "Una persona revisa cada solicitud. En «Dar de alta» ves cómo va la tuya. Si ya está publicada y no ves tu panel, cierra la sesión y vuelve a entrar.",
        enlaces: [{ texto: "Ver mi solicitud", pagina: "alta.html" }]
    },
    {
        id: "suspendido",
        pregunta: "¿Por qué está suspendido mi negocio?",
        claves: ["suspend", "suspendido mi negocio", "suspendisteis mi negocio", "suspendido el negocio", "negocio suspendido", "negocio esta suspendido", "rechazado mi solicitud", "rechaz", "retirado mi negocio", "no aparece mi negocio"],
        respuesta: "Te hemos enviado un correo con el motivo, y también lo ves al abrir tu panel. Si es un error o ya lo has arreglado, responde a ese correo y lo volvemos a mirar.",
        enlaces: [{ texto: "Abrir mi panel", pagina: "panel.html" }, { texto: "Cómo lo decidimos", pagina: "condiciones.html#suspension" }],
        para: []
    },
    {
        id: "orden",
        pregunta: "¿Cómo se ordena la lista de negocios?",
        claves: ["orden", "salir antes", "salir primero", "salir el primero", "aparecer primero", "posicion"],
        respuesta: "Por orden alfabético. Nadie puede pagar para salir antes.",
        para: []
    },
    {
        id: "denuncia",
        pregunta: "Quiero avisar de algo ilegal o falso",
        claves: ["ilegal", "denunci", "falso", "falsa", "estafa", "engan", "suplant", "mis fotos"],
        respuesta: "Dinos qué has visto y dónde. Lo revisa una persona y te contamos por correo qué hemos decidido.",
        enlaces: [{ texto: "Avisar", pagina: "contacto.html?asunto=denuncia" }],
        para: []
    },
    {
        id: "apuntar",
        pregunta: "¿Cómo apunto a un cliente que llama?",
        claves: ["apunt", "me llama", "ha llamado", "por telefono", "anadir cita", "anado una cita", "anadir una cita", "meter una cita", "sin cuenta"],
        respuesta: "Llama al negocio: su teléfono está en su página y te pueden apuntar ellos. También puedes reservar tú en «Negocios».",
        enlaces: [{ texto: "Ver negocios", pagina: "negocios.html" }],
        dueno: {
            respuesta: "En tu «Agenda», pulsa «Añadir cita», escribe su nombre y elige el servicio, el día y la hora. Queda confirmada y esa hora ya no se puede reservar en la web.",
            enlaces: [{ texto: "Abrir mi agenda", pagina: "panel.html" }]
        },
        para: ["BUSINESS_OWNER"]
    },
    {
        id: "calendario",
        pregunta: "¿Puedo guardar la cita en mi calendario?",
        claves: ["calendario", "google calendar", "repetir", "la misma cita", "otra vez la cita"],
        respuesta: "Sí. En «Mis citas», pulsa «Añadir al calendario» y ábrelo con el calendario de tu móvil. Si cambias la hora, añádela otra vez. Para volver a pedir una cita anterior, pulsa «Repetir».",
        enlaces: [{ texto: "Ir a mis citas", pagina: "citas.html" }],
        para: ["CLIENTE"]
    },
    {
        id: "limite",
        pregunta: "No me deja reservar más citas",
        claves: ["no me deja reservar", "5 citas", "cinco citas", "mas citas", "limite", "maximo", "antelacion", "no acepta reservas"],
        respuesta: "Puedes tener hasta 5 citas pendientes en cada negocio y reservar con 6 meses de antelación como máximo. Si un negocio no acepta reservas, llámale: el teléfono está en su página."
    },
    {
        id: "tarde",
        pregunta: "Voy a llegar tarde",
        claves: ["llego tarde", "llegar tarde", "tarde a mi cita", "retraso", "retras"],
        respuesta: "Llama al negocio para avisar: es quien sabe si te puede esperar. Si prefieres otra hora, cámbiala antes de que empiece la cita.",
        conCitas: true
    },
    {
        id: "no-contesta",
        pregunta: "El negocio no me contesta",
        claves: ["no contesta", "no me contesta", "no responde", "no me responde", "no me coge", "no cogen el telefono", "estaba cerrado"],
        respuesta: "Su teléfono y su dirección están en su página. Si sigue sin responder, déjanos un mensaje con el nombre del negocio y el día de tu cita, y lo miramos.",
        soporte: true
    },
    {
        id: "datos-negocio",
        pregunta: "¿Cómo cambio la dirección o el teléfono de mi negocio?",
        claves: ["direccion de mi negocio", "telefono de mi negocio", "nombre de mi negocio", "nombre del negocio", "datos de mi negocio", "datos del negocio", "descripcion", "me he mudado"],
        respuesta: "En tu panel, abre «Negocio» y pulsa «Cambiar» en el dato que quieras. Tus clientes lo ven al momento.",
        enlaces: [{ texto: "Cambiar los datos", pagina: "panel.html?ver=datos" }],
        para: ["BUSINESS_OWNER"]
    },
    {
        id: "aplicacion",
        pregunta: "¿Hay aplicación para el móvil?",
        claves: ["aplicacion", "app", "descargar", "instalar", "play store", "app store"],
        respuesta: "No hace falta instalar nada: la web funciona igual en el móvil. Guárdala en la pantalla de inicio desde el menú de tu navegador y la tendrás a mano."
    },
    {
        id: "persona",
        pregunta: "Quiero hablar con una persona",
        claves: ["persona", "humano", "soporte", "contact", "hablar", "escribiros", "ayuda", "problema", "error", "no funciona", "fallo", "queja"],
        soporte: true,
        respuesta: "Cuéntanos qué ha pasado y te responderemos por correo. Si es sobre una cita, dinos el negocio y el día. No nos mandes nunca tu contraseña.",
        para: ["", "CLIENTE", "BUSINESS_OWNER", "ADMIN"]
    }
];

const SALUDO = /^(hola|buenas|buenos dias|buenas tardes|buenas noches|hey)\b/;
const GRACIAS = /^(muchas )?gracias\b|^(vale|ok|perfecto|genial)$/;

/* Faltas de ortografía */

// Cómo suena: "recerbo" y "reservo" quedan igual
const sonido = (palabra) => palabra
    .replace(/qu(?=[ei])|c(?![eihy])|q/g, "k").replace(/ll/g, "y").replace(/h/g, "")
    .replace(/c(?=[eiy])|z/g, "s").replace(/v/g, "b").replace(/g(?=[ei])/g, "j");

// Letras que hay que cambiar, quitar, poner o intercambiar para pasar de una a otra
function distancia(a, b) {
    const d = Array.from({ length: a.length + 1 }, (_, i) => [i]);
    for (let j = 0; j <= b.length; j++) {
        d[0][j] = j;
    }
    for (let i = 1; i <= a.length; i++) {
        for (let j = 1; j <= b.length; j++) {
            const coste = a[i - 1] === b[j - 1] ? 0 : 1;
            d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + coste);
            if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) {
                d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
            }
        }
    }
    return d[a.length][b.length];
}

// Bien escritas y parecidas a otras del chat: no se tocan
const CORRECTAS = new Set(`cuenta cuentas cuando cuanto cuantos cuantas cuales donde como quien tengo tiene tienes puedo puede
    puedes quiero quisiera necesito para pero esta este esto otra otro nuevo nueva ahora antes despues siempre nunca mucho
    hacer hacerme darme darse poner pongo entrar entro salir salgo siguiente semana medio media mejor menos algo alguien
    tarde noche receta parte corte cortar cortarme pasar pasado cosas casas carta cartas venta ventas centro cerca
    tener haber estar debo debe dejar llevo lleva llega tarda queda quedan falta faltan`.split(/\s+/));

// Palabras que el chat sabe leer y que no están en las claves
const OTRAS = `que hay hora horas cita citas hueco huecos libre libres abre abren abierto cierra cierran cerrado horario precio
    precios cuesta cuestan vale telefono llamar direccion donde hoy manana lunes martes miercoles jueves viernes sabado domingo
    peluqueria peluquerias barberia barberias estetica manicura pedicura masaje masajes gimnasio entrenador entrenamiento
    busco buscar proxima proximas suscripcion agenda pendientes confirmar solicitudes`.split(/\s+/);

const RAICES = [...new Set(TEMAS.flatMap((tema) => tema.claves).filter((clave) => !clave.includes(" ")))];
const VOCABULARIO = [...new Set([...OTRAS, ...TEMAS.flatMap((tema) => tema.claves).flatMap((clave) => clave.split(" "))])]
    .filter((palabra) => palabra.length >= 3);

function corregirPalabra(palabra, vocabulario) {
    if (palabra.length < 2 || CORRECTAS.has(palabra) || vocabulario.includes(palabra)
        || RAICES.some((raiz) => palabra.startsWith(raiz))) {
        return palabra;
    }
    const suena = sonido(palabra);
    const igual = vocabulario.find((buena) => sonido(buena) === suena);
    if (igual || palabra.length < 5) {
        return igual ?? palabra;
    }
    const maximo = palabra.length >= 8 ? 2 : 1;
    const [mejor] = vocabulario
        .filter((buena) => buena.length >= 5 && sonido(buena)[0] === suena[0])
        .map((buena) => [distancia(suena, sonido(buena)), buena])
        .filter(([fallos]) => fallos <= maximo)
        .sort(([a], [b]) => a - b);
    return mejor?.[1] ?? palabra;
}

// Sin tildes, mayúsculas ni signos, y con las faltas corregidas. nombres: palabras propias que también valen
export function limpiar(escrito, nombres = []) {
    const vocabulario = nombres.length ? [...VOCABULARIO, ...nombres] : VOCABULARIO;
    return simplificar(escrito).replace(/[^a-z0-9, ]/g, " ").replace(/\s+/g, " ").trim()
        .split(" ").map((palabra) => corregirPalabra(palabra, vocabulario)).join(" ");
}

// Las frases valen tanto como palabras tienen: cuanto más concreta, más seguro
function puntuar(tema, texto) {
    const palabras = texto.split(" ");
    const suenan = palabras.map(sonido);
    return tema.claves.reduce((total, clave) => {
        if (clave.includes(" ")) {
            return total + (` ${texto}`.includes(` ${clave}`) ? clave.split(" ").length : 0);
        }
        const suena = sonido(clave);
        return total + (palabras.some((palabra) => palabra.startsWith(clave))
            || (clave.length >= 5 && suenan.some((palabra, i) => palabra.startsWith(suena) && !CORRECTAS.has(palabras[i]))) ? 1 : 0);
    }, 0);
}

// Al dueño se le explica desde su panel
export const paraRol = (tema, rol) => rol === "BUSINESS_OWNER" && tema.dueno ? { ...tema, conCitas: false, ...tema.dueno } : tema;

export const buscarTema = (id) => TEMAS.find((tema) => tema.id === id);

/**
 * Devuelve { respuesta, enlaces, opciones, soporte, conCitas }.
 * opciones: preguntas para elegir si hay duda. soporte: se ofrece escribir a una persona.
 */
export function responder(escrito, rol = "") {
    const texto = limpiar(escrito);
    const mejores = TEMAS
        .map((tema) => ({ tema, puntos: puntuar(tema, texto) }))
        .filter(({ puntos }) => puntos > 0)
        .sort((a, b) => b.puntos - a.puntos);

    if (!mejores.length) {
        if (SALUDO.test(texto)) {
            return { respuesta: "¡Hola! Cuéntame qué necesitas." };
        }
        if (GRACIAS.test(texto)) {
            return { respuesta: "De nada. Aquí estoy si necesitas algo más." };
        }
        return {
            respuesta: "Eso no lo sé contestar. Prueba con otras palabras o déjanos un mensaje y te responde una persona.",
            soporte: true,
            sinRespuesta: true
        };
    }

    const empatados = mejores.filter(({ puntos }) => puntos === mejores[0].puntos).map(({ tema }) => tema);
    return empatados.length === 1
        ? paraRol(empatados[0], rol)
        : { respuesta: "¿A cuál de estas cosas te refieres?", opciones: empatados.slice(0, 4).map((tema) => tema.pregunta) };
}
