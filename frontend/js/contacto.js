// Página de Contacto: el mensaje llega a nuestro buzón y se responde por correo
import { enviarMensaje, obtenerNegocio, obtenerUsuario } from "./api.js";
import { conBotonOcupado, errorEmail, limpiarEmail, mostrarAviso, mostrarErrores } from "./forms.js";
import { leerSesion } from "./session.js";

const MIN_MENSAJE = 10;
// A dónde vuelve cada persona
const INICIO = {
    CLIENTE: ["Mis citas", "citas.html"],
    BUSINESS_OWNER: ["Mi negocio", "panel.html"],
    ADMIN: ["Administración", "admin.html"]
};

const porId = (id) => document.getElementById(id);
const formulario = porId("formulario");
const { nombre, email, asunto, donde, mensaje, verdad } = formulario.elements;

const parametros = new URLSearchParams(location.search);
// Al avisar desde la página de un negocio: contacto.html?asunto=denuncia&negocio=7
const negocioId = Number(parametros.get("negocio"));
const AYUDA = porId("mensaje-ayuda").textContent;

let conSesion = false;

const esDenuncia = () => asunto.value === "denuncia";

// Para avisar de un contenido hace falta saber dónde está
function mostrarCampos() {
    porId("campo-donde").hidden = !esDenuncia();
    porId("campo-verdad").hidden = !esDenuncia();
    porId("mensaje-titulo").textContent = esDenuncia() ? "¿Qué pasa y por qué crees que es ilegal o falso?" : "Mensaje";
    porId("mensaje-ayuda").textContent = esDenuncia()
        ? "Copia el texto o di qué se ve. Te diremos por correo lo que decidamos." : AYUDA;
}

async function prepararDenuncia() {
    if (esDenuncia() && negocioId && leerSesion()) {
        try {
            const { name } = await obtenerNegocio(negocioId);
            donde.value ||= name.slice(0, donde.maxLength);
        } catch {
            // Lo escribe la persona
        }
    }
}

// Con la sesión iniciada ya sabemos quién es y a qué correo responder
async function prepararSesion() {
    const sesion = leerSesion();
    if (!sesion) {
        return;
    }
    const [texto, pagina] = INICIO[sesion.rol] ?? INICIO.CLIENTE;
    porId("entrar").textContent = texto;
    porId("entrar").href = pagina;

    try {
        const usuario = await obtenerUsuario(sesion.id);
        conSesion = true;
        email.value = usuario.email;
        porId("campo-nombre").hidden = true;
        porId("campo-email").hidden = true;
        porId("responder").hidden = false;
        porId("responder").textContent = `Te responderemos a ${usuario.email}.`;
    } catch {
        // Si la sesión ya no vale, puede escribir igual con su nombre y su correo
    }
}

formulario.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    mostrarAviso("");
    const correo = limpiarEmail(email.value);
    const texto = mensaje.value.trim();

    if (!mostrarErrores({
        nombre: conSesion || nombre.value.trim() ? "" : "Escribe tu nombre.",
        email: conSesion ? "" : errorEmail(correo),
        asunto: asunto.value ? "" : "Elige uno de la lista.",
        donde: !esDenuncia() || donde.value.trim() ? "" : "Escribe el nombre del negocio o la página.",
        mensaje: texto.length >= MIN_MENSAJE ? "" : "Cuéntanos un poco más para poder ayudarte.",
        verdad: !esDenuncia() || verdad.checked ? "" : "Marca la casilla para enviarlo."
    })) {
        return;
    }

    await conBotonOcupado("Enviando…", async () => {
        try {
            await enviarMensaje({
                mensaje: texto,
                asunto: asunto.selectedOptions[0].textContent,
                nombre: nombre.value.trim(),
                email: correo,
                pagina: esDenuncia() ? `${donde.value.trim()}${negocioId ? ` (n.º ${negocioId})` : ""}` : "contacto.html",
                denuncia: esDenuncia()
            });
            formulario.hidden = true;
            porId("hecho").hidden = false;
            porId("hecho-texto").textContent = `${esDenuncia() ? "Lo revisará una persona y te diremos qué decidimos en" : "Te responderemos a"} ${correo}. Si no ves nuestra respuesta, mira en la carpeta de spam.`;
            porId("hecho-titulo").focus();
        } catch (error) {
            // 503: el correo no ha salido
            mostrarAviso(error.estado === 503 ? "No se ha podido enviar. Inténtalo dentro de unos minutos." : error.message);
        }
    });
});

porId("otro").addEventListener("click", () => {
    mensaje.value = "";
    asunto.value = "";
    donde.value = "";
    verdad.checked = false;
    mostrarCampos();
    porId("hecho").hidden = true;
    formulario.hidden = false;
    asunto.focus();
});

// contacto.html?asunto=datos lo deja elegido
const pedido = parametros.get("asunto");
if ([...asunto.options].some((opcion) => opcion.value === pedido)) {
    asunto.value = pedido;
}
asunto.addEventListener("change", mostrarCampos);
mostrarCampos();
prepararDenuncia();
prepararSesion();
