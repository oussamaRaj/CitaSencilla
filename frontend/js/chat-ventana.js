// La ventana del chat de ayuda. La carga chat.js cuando hace falta. Contesta en el navegador, con respuestas escritas
// (chat-respuestas.js) y con datos de la propia persona (chat-datos.js). Nada sale de aquí salvo
// el mensaje a soporte, y solo si la persona lo envía.
import { enviarMensaje } from "./api.js";
import { proximasCitas, responderConDatos } from "./chat-datos.js";
import { buscarTema, paraRol, responder, TEMAS } from "./chat-respuestas.js";
import { errorEmail, limpiarEmail } from "./forms.js";
import { crear, crearBoton } from "./page.js";
import { CHAT, leerSesion } from "./session.js";

const MAX_GUARDADOS = 30;
const MIN_MENSAJE = 10;

const enlaceA = ({ pagina, href }) => href ?? new URL(`../pages/${pagina}`, import.meta.url).href;
const paginaActual = location.pathname.split("/").pop() || "index.html";
const negocioAbierto = paginaActual === "reserva.html" ? Number(new URLSearchParams(location.search).get("negocio")) : 0;

const abrir = document.querySelector(".chat-abrir");

const mensajes = crear("div", { clase: "chat-mensajes", role: "log", "aria-label": "Conversación", tabindex: "0" });
const campo = crear("input", {
    type: "text", id: "chat-pregunta", maxlength: "200", autocomplete: "off", placeholder: "Escribe tu pregunta"
});
const formulario = crear("form", { clase: "chat-formulario" },
    crear("label", { clase: "chat-oculto", for: "chat-pregunta", texto: "Tu pregunta" }),
    campo,
    crear("button", { clase: "boton", type: "submit", texto: "Enviar" })
);
const panel = crear("section", { id: "chat", clase: "chat", "aria-label": "Ayuda" },
    crear("div", { clase: "chat-cabecera" },
        crear("div", {},
            crear("b", { texto: "Ayuda" }),
            crear("span", { texto: "Asistente automático" })
        ),
        crear("div", { clase: "chat-acciones" },
            crearBoton("Vaciar", "boton-texto", reiniciar),
            crearBoton("Cerrar", "boton-texto", () => mostrar(false))
        )
    ),
    mensajes,
    formulario
);
panel.hidden = true;

/* Conversación. Se conserva al cambiar de página y se borra al cerrar la pestaña o la sesión */

let historia = [];
let ultimaPregunta = "";

function guardar(entrada) {
    historia = [...historia, entrada].slice(-MAX_GUARDADOS);
    try {
        sessionStorage.setItem(CHAT, JSON.stringify(historia));
    } catch {
        // Sin sitio o sin permiso: la conversación dura lo que esta página
    }
}

function recuperar() {
    try {
        historia = JSON.parse(sessionStorage.getItem(CHAT)) ?? [];
    } catch {
        historia = [];
    }
    for (const entrada of historia) {
        entrada.mia ? pintarPregunta(entrada.mia) : pintarRespuesta(entrada);
    }
}

function pintarPregunta(texto) {
    const pregunta = crear("p", { clase: "chat-mensaje chat-mia", texto });
    mensajes.append(pregunta);
    return pregunta;
}

const crearEnlaces = (enlaces = []) => enlaces.length
    ? [crear("div", { clase: "chat-enlaces" }, ...enlaces.map((enlace) => crear("a", {
        href: enlaceA(enlace), texto: enlace.texto, ...(enlace.href?.startsWith("https:") ? { target: "_blank", rel: "noopener" } : {})
    })))] : [];

function pintarRespuesta({ respuesta, lista = [], enlaces, opciones = [], soporte }) {
    mensajes.append(crear("div", { clase: "chat-mensaje" },
        crear("p", { texto: respuesta }),
        ...(lista.length ? [crear("ul", { clase: "chat-lista" }, ...lista.map((elemento) =>
            crear("li", { clase: elemento.junto ? "chat-junto" : "" },
                crear("b", { texto: elemento.titulo }), crear("span", { texto: elemento.detalle }), ...crearEnlaces(elemento.enlaces))))] : []),
        ...crearEnlaces(enlaces)));

    const botones = [
        ...opciones.map((texto) => crearBoton(texto, "", () => preguntar(texto))),
        ...(soporte ? [crearBoton("Dejar un mensaje", "", pedirMensaje)] : [])
    ];
    if (botones.length) {
        mensajes.append(crear("div", { clase: "chat-opciones" }, ...botones));
    }
}

// Solo lo que hace falta para volver a pintarla
function contestar({ respuesta, lista, enlaces, opciones, soporte }) {
    const entrada = { respuesta, lista, enlaces, opciones, soporte };
    pintarRespuesta(entrada);
    guardar(entrada);
}

async function buscarRespuesta(texto) {
    const sesion = leerSesion();
    // Las preguntas de los botones ya tienen su respuesta
    const exacto = TEMAS.find((tema) => tema.pregunta === texto);
    const fija = exacto ? paraRol(exacto, sesion?.rol) : responder(texto, sesion?.rol);
    try {
        const conDatos = exacto ? null : await responderConDatos(texto, sesion, negocioAbierto);
        if (conDatos) {
            return conDatos;
        }
        if (fija.conCitas && sesion?.rol === "CLIENTE") {
            return { ...fija, lista: await proximasCitas(sesion.id) };
        }
    } catch (error) {
        if (error.estado === 401) {
            return { respuesta: "Tu sesión ha caducado. Entra otra vez y pregúntamelo de nuevo.", enlaces: [{ texto: "Iniciar sesión", pagina: "login.html" }] };
        }
        // Sin datos queda la respuesta fija. Si tampoco la hay, se dice lo que ha pasado
        if (fija.sinRespuesta) {
            return { respuesta: "Ahora mismo no puedo consultarlo. Inténtalo dentro de un momento.", soporte: true };
        }
    }
    return fija;
}

let ocupado = false;

async function preguntar(texto) {
    if (ocupado) {
        return;
    }
    ocupado = true;
    ultimaPregunta = texto;
    mensajes.querySelector(".chat-soporte")?.remove();
    const pregunta = pintarPregunta(texto);
    guardar({ mia: texto });
    const espera = crear("p", { clase: "chat-mensaje chat-espera", texto: "Buscando…" });
    mensajes.append(espera);
    mensajes.scrollTop = mensajes.scrollHeight;

    const respuesta = await buscarRespuesta(texto);
    espera.remove();
    contestar(respuesta);
    ocupado = false;
    // La pregunta queda arriba y la respuesta se lee desde el principio
    mensajes.scrollTop = pregunta.offsetTop - mensajes.offsetTop - 12;
}

/* Mensaje a soporte */

function pedirMensaje() {
    mensajes.querySelector(".chat-soporte")?.remove();
    const conSesion = Boolean(leerSesion());
    const correo = crear("input", { type: "email", id: "chat-correo", autocomplete: "email", maxlength: "255" });
    const mensaje = crear("textarea", { id: "chat-mensaje", rows: "4", maxlength: "2000" });
    const error = crear("p", { clase: "error", role: "alert" });
    const enviar = crear("button", { clase: "boton", type: "submit", texto: "Enviar mensaje" });
    // Si no hemos sabido contestarle, ya lo tiene escrito
    mensaje.value = responder(ultimaPregunta).sinRespuesta ? ultimaPregunta : "";

    const caja = crear("form", { clase: "chat-soporte", novalidate: "" },
        ...(conSesion ? [] : [crear("div", { clase: "campo" }, crear("label", { for: "chat-correo", texto: "Tu correo, para responderte" }), correo)]),
        crear("div", { clase: "campo" }, crear("label", { for: "chat-mensaje", texto: "¿Qué ha pasado?" }), mensaje,
            crear("span", { clase: "ayuda", texto: "No pongas nunca tu contraseña." })),
        error, enviar);
    caja.addEventListener("submit", async (evento) => {
        evento.preventDefault();
        const texto = mensaje.value.trim();
        const email = limpiarEmail(correo.value);
        const fallo = (!conSesion && errorEmail(email)) || (texto.length < MIN_MENSAJE ? "Cuéntanos un poco más para poder ayudarte." : "");
        error.textContent = fallo;
        if (fallo) {
            return;
        }
        enviar.disabled = true;
        try {
            await enviarMensaje({ mensaje: texto, asunto: "Desde el chat", email: conSesion ? undefined : email, pagina: paginaActual });
            caja.remove();
            contestar({ respuesta: `Mensaje enviado. Te responderemos ${conSesion ? "al correo de tu cuenta" : `a ${email}`}.` });
            mensajes.scrollTop = mensajes.scrollHeight;
            mensajes.focus();
        } catch (problema) {
            error.textContent = problema.estado === 503 || problema.estado === 0
                ? "No se ha podido enviar. Inténtalo dentro de unos minutos." : problema.message;
            enviar.disabled = false;
        }
    });
    mensajes.append(caja);
    caja.scrollIntoView({ block: "nearest" });
    (conSesion ? mensaje : correo).focus();
}

/* Abrir y cerrar */

// Lo que más pregunta cada persona, según quién es y dónde está
function sugerencias() {
    const rol = leerSesion()?.rol ?? "";
    const propias = {
        CLIENTE: negocioAbierto ? ["¿Qué horario tiene?", "¿Cuándo hay hueco?", "¿Cuánto cuesta?"]
            : ["¿Cuándo es mi próxima cita?", "Busco una peluquería"],
        BUSINESS_OWNER: ["¿Qué citas tengo hoy?", "¿Qué me falta por confirmar?", "¿Cómo apunto a un cliente que llama?"],
        ADMIN: ["¿Hay solicitudes pendientes?"]
    }[rol] ?? [];
    const persona = buscarTema("persona");
    const fijas = TEMAS.filter((tema) => tema !== persona && tema.para?.includes(rol)).map((tema) => tema.pregunta);
    return [...propias, ...fijas].slice(0, 5).concat(persona.pregunta);
}

function saludar() {
    pintarRespuesta({ respuesta: "Hola. ¿En qué te ayudo? Elige una pregunta o escribe la tuya.", opciones: sugerencias() });
}

function reiniciar() {
    historia = [];
    try {
        sessionStorage.removeItem(CHAT);
    } catch {
        // No había nada guardado
    }
    mensajes.replaceChildren();
    saludar();
    enfocar();
}

// En el móvil, ir directo al campo abriría el teclado encima de las preguntas
const enfocar = () => (matchMedia("(pointer: coarse)").matches ? mensajes : campo).focus();

export const alternar = () => mostrar(panel.hidden);

function mostrar(abierto) {
    if (abierto && !mensajes.childElementCount) {
        recuperar();
        if (!historia.length) {
            saludar();
        }
    }
    panel.hidden = !abierto;
    abrir.setAttribute("aria-expanded", String(abierto));
    document.body.classList.toggle("chat-abierta", abierto);
    if (abierto) {
        mensajes.scrollTop = historia.length ? mensajes.scrollHeight : 0;
        enfocar();
    } else {
        abrir.focus();
    }
}

formulario.addEventListener("submit", (evento) => {
    evento.preventDefault();
    const texto = campo.value.trim();
    if (texto && !ocupado) {
        campo.value = "";
        preguntar(texto);
    }
});

panel.addEventListener("keydown", (evento) => {
    if (evento.key === "Escape") {
        mostrar(false);
    }
});

document.body.append(panel);
