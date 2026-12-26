// Ajustes: datos, acceso, negocio, ayuda y eliminar la cuenta. Cada apartado tiene su dirección (#acceso)
import {
    activarVerificacion, cambiarClave, cambiarCorreo, crearClaveMovil, eliminarCuenta, guardarDatos,
    obtenerUsuario, obtenerVerificacion, pedirCodigoClave, pedirCodigoCorreo, quitarVerificacion
} from "./api.js";
import { errorCodigo, errorEmail, limpiarCodigo, limpiarEmail, mostrarErrores } from "./forms.js";
import { crear, exigirSesion, explicarError } from "./page.js";
import { cerrarSesion, guardarSesion } from "./session.js";

const MARGEN_QR = 4;

const porId = (id) => document.getElementById(id);
const sesion = exigirSesion("cuenta");

const errorTelefono = (telefono) =>
    !telefono.trim() || /^\+?\d{9,15}$/.test(telefono.replace(/[\s().-]/g, ""))
        ? "" : "Revisa el teléfono. Debe ser como 600 111 222.";
const errorClave = (clave) => clave ? "" : "Escribe tu contraseña.";

/* Apartados */

// Quién no ve cada apartado
const OCULTOS = {
    negocio: () => sesion.rol !== "BUSINESS_OWNER",
    eliminar: () => sesion.rol === "ADMIN"
};

// Sin apartado en la dirección, el ordenador enseña el primero y el móvil solo el menú
function mostrarApartado() {
    const enlaces = [...porId("menu").children].filter((enlace) => !enlace.hidden);
    const pedido = enlaces.find((enlace) => enlace.hash === location.hash);
    const elegido = pedido ?? enlaces[0];

    cerrar();
    porId("ajustes").classList.toggle("dentro", Boolean(pedido));
    for (const enlace of porId("menu").children) {
        const actual = enlace === elegido;
        porId(enlace.hash.slice(1)).hidden = !actual;
        enlace.setAttribute("aria-current", String(actual));
    }
    scrollTo(0, 0);
    return pedido;
}

function prepararApartados() {
    for (const [id, oculto] of Object.entries(OCULTOS)) {
        porId("menu").querySelector(`[href="#${id}"]`).hidden = oculto();
    }

    mostrarApartado();
    addEventListener("hashchange", () => {
        const pedido = mostrarApartado();
        (pedido ? porId(`${pedido.hash.slice(1)}-titulo`) : porId("menu").firstElementChild).focus({ preventScroll: true });
    });
}

/* Filas: solo hay un formulario abierto a la vez */

let abierta = null;
// Qué hay que dejar como al principio al cerrar cada fila
const alCerrar = {};

function cerrar() {
    if (!abierta) {
        return;
    }
    const fila = abierta;
    abierta = null;

    fila.querySelector(".ajuste-panel").hidden = true;
    fila.querySelector("[data-abrir]").setAttribute("aria-expanded", "false");
    for (const formulario of fila.querySelectorAll("form")) {
        formulario.reset();
        formulario.querySelector(".aviso")?.remove();
        mostrarErrores(Object.fromEntries([...formulario.querySelectorAll("input")].map((campo) => [campo.id, ""])));
    }
    alCerrar[fila.id]?.();
}

function abrir(fila) {
    cerrar();
    for (const hecho of document.querySelectorAll(".ajuste-hecho")) {
        hecho.textContent = "";
    }
    abierta = fila;
    fila.querySelector(".ajuste-panel").hidden = false;
    fila.querySelector("[data-abrir]").setAttribute("aria-expanded", "true");
    [...fila.querySelectorAll("input")].find((campo) => campo.offsetParent)?.focus();
}

// Cierra la fila y lo confirma en ella
function terminar(mensaje) {
    const fila = abierta;
    cerrar();
    fila.querySelector(".ajuste-hecho").textContent = mensaje;
    fila.querySelector("[data-abrir]").focus();
}

for (const fila of document.querySelectorAll(".ajuste[id]")) {
    fila.querySelector("[data-abrir]").addEventListener("click", () => abrir(fila));
    for (const boton of fila.querySelectorAll("[data-cerrar]")) {
        boton.addEventListener("click", () => {
            cerrar();
            fila.querySelector("[data-abrir]").focus();
        });
    }
}

// validar devuelve los errores de cada campo; enviar hace la petición
function prepararFormulario(id, validar, enviar) {
    const formulario = porId(id);

    formulario.addEventListener("submit", async (evento) => {
        evento.preventDefault();
        formulario.querySelector(".aviso")?.remove();
        if (!mostrarErrores(validar(formulario.elements))) {
            return;
        }

        const boton = formulario.querySelector("[type=submit]");
        boton.disabled = true;
        try {
            await enviar(formulario.elements);
        } catch (error) {
            formulario.prepend(crear("p", { clase: "aviso", role: "alert", texto: explicarError(error, "cuenta") }));
        } finally {
            boton.disabled = false;
        }
    });
}

// Dibuja el QR aquí mismo: la clave no se envía a ninguna otra web
async function pintarQr(texto) {
    // Solo lo usa el administrador, así que no se descarga hasta entonces
    const { default: qrcode } = await import("./vendor/qrcode.js");
    const qr = qrcode(0, "M");
    qr.addData(texto);
    qr.make();

    const lado = qr.getModuleCount();
    let trazo = "";
    for (let fila = 0; fila < lado; fila++) {
        for (let columna = 0; columna < lado; columna++) {
            if (qr.isDark(fila, columna)) {
                trazo += `M${columna + MARGEN_QR} ${fila + MARGEN_QR}h1v1h-1z`;
            }
        }
    }

    const camino = document.createElementNS("http://www.w3.org/2000/svg", "path");
    camino.setAttribute("d", trazo);
    porId("qr").setAttribute("viewBox", `0 0 ${lado + MARGEN_QR * 2} ${lado + MARGEN_QR * 2}`);
    porId("qr").replaceChildren(camino);
}

function pintarVerificacion(activada) {
    const boton = porId("ajuste-verificacion").querySelector("[data-abrir]");
    porId("ajuste-verificacion").hidden = false;
    porId("valor-verificacion").textContent = activada ? "Activado: se pide al entrar" : "Desactivado";
    boton.firstChild.textContent = activada ? "Quitar" : "Activar";

    alCerrar["ajuste-verificacion"] = () => {
        porId("formulario-crear").hidden = activada;
        porId("formulario-activar").hidden = true;
        porId("formulario-quitar").hidden = !activada;
        porId("qr").replaceChildren();
        porId("clave-movil").textContent = "";
    };
    alCerrar["ajuste-verificacion"]();
}

let usuario = null;

function pintarUsuario(datos) {
    usuario = datos;
    porId("valor-nombre").textContent = datos.name;
    porId("valor-correo").textContent = datos.email;
    porId("valor-telefono").textContent = datos.phone || "Sin teléfono";
    porId("valor-telefono").classList.toggle("vacio", !datos.phone);
    porId("ajuste-telefono").querySelector("[data-abrir]").firstChild.textContent = datos.phone ? "Cambiar" : "Añadir";
    // defaultValue: al vaciar el formulario vuelven estos datos
    porId("nombre").defaultValue = datos.name ?? "";
    porId("telefono").defaultValue = datos.phone ?? "";
}

prepararFormulario("formulario-nombre",
    ({ nombre }) => ({ nombre: nombre.value.trim() ? "" : "Escribe tu nombre." }),
    async ({ nombre }) => {
        pintarUsuario(await guardarDatos(sesion.id, nombre.value.trim(), usuario.phone ?? ""));
        terminar("Nombre guardado.");
    });

prepararFormulario("formulario-telefono",
    ({ telefono }) => ({ telefono: errorTelefono(telefono.value) }),
    async ({ telefono }) => {
        pintarUsuario(await guardarDatos(sesion.id, usuario.name, telefono.value.trim()));
        terminar(usuario.phone ? "Teléfono guardado." : "Teléfono quitado.");
    });

// Paso 1: enviar el código al correo nuevo. Paso 2: confirmarlo.
// Mientras se espera el código no se puede tocar el correo: el código solo vale para ese.
function mostrarPasoCorreo(conCodigo) {
    porId("campo-codigo-nuevo").hidden = !conCodigo;
    porId("correo-nuevo").readOnly = conCodigo;
    porId("clave-correo").closest(".campo").hidden = conCodigo;
    porId("boton-correo").textContent = conCodigo ? "Cambiar correo" : "Enviar código";
    porId("codigo-nuevo").value = "";
}

alCerrar["ajuste-correo"] = () => mostrarPasoCorreo(false);

prepararFormulario("formulario-correo",
    (campos) => porId("campo-codigo-nuevo").hidden
        ? {
            "correo-nuevo": errorEmail(limpiarEmail(campos["correo-nuevo"].value)),
            "clave-correo": errorClave(campos["clave-correo"].value)
        }
        : { "codigo-nuevo": errorCodigo(limpiarCodigo(campos["codigo-nuevo"].value)) },
    async (campos) => {
        if (porId("campo-codigo-nuevo").hidden) {
            await pedirCodigoCorreo(sesion.id, campos["clave-correo"].value, limpiarEmail(campos["correo-nuevo"].value));
            mostrarPasoCorreo(true);
            campos["codigo-nuevo"].focus();
            return;
        }
        // Se cierran las sesiones de los demás dispositivos; este sigue con una nueva
        guardarSesion((await cambiarCorreo(sesion.id, limpiarCodigo(campos["codigo-nuevo"].value))).token);
        pintarUsuario(await obtenerUsuario(sesion.id));
        terminar("Correo cambiado. Úsalo la próxima vez que entres.");
    });

// Paso 1: enviar el código al correo. Paso 2: cambiar la contraseña con ese código.
function mostrarPasoClave(conCodigo) {
    porId("campo-codigo-correo").hidden = !conCodigo;
    porId("boton-clave").textContent = conCodigo ? "Cambiar contraseña" : "Enviar código a mi correo";
    porId("codigo-correo").value = "";
}

alCerrar["ajuste-clave"] = () => mostrarPasoClave(false);

prepararFormulario("formulario-clave",
    ({ actual, nueva, "codigo-correo": codigo }) => ({
        "codigo-correo": porId("campo-codigo-correo").hidden ? "" : errorCodigo(limpiarCodigo(codigo.value)),
        actual: errorClave(actual.value),
        nueva: nueva.value.length < 8 ? "La contraseña debe tener al menos 8 caracteres."
            : nueva.value === actual.value ? "Elige una contraseña distinta de la actual." : ""
    }),
    async ({ actual, nueva, "codigo-correo": codigo }) => {
        if (porId("campo-codigo-correo").hidden) {
            await pedirCodigoClave(sesion.id, actual.value);
            mostrarPasoClave(true);
            codigo.focus();
            return;
        }
        guardarSesion((await cambiarClave(sesion.id, actual.value, nueva.value, limpiarCodigo(codigo.value))).token);
        terminar("Contraseña cambiada. Hemos cerrado tu sesión en los demás dispositivos.");
    });

prepararFormulario("formulario-crear",
    (campos) => ({ "clave-crear": errorClave(campos["clave-crear"].value) }),
    async (campos) => {
        const { secret, uri } = await crearClaveMovil(campos["clave-crear"].value);
        await pintarQr(uri);
        porId("clave-movil").textContent = secret.match(/.{1,4}/g).join(" ");
        porId("formulario-crear").hidden = true;
        porId("formulario-activar").hidden = false;
        porId("codigo-activar").focus();
    });

prepararFormulario("formulario-activar",
    (campos) => ({ "codigo-activar": errorCodigo(limpiarCodigo(campos["codigo-activar"].value)) }),
    async (campos) => {
        await activarVerificacion(limpiarCodigo(campos["codigo-activar"].value));
        pintarVerificacion(true);
        terminar("Código activado. No borres la cuenta de CitaSencilla de la aplicación de tu móvil.");
    });

prepararFormulario("formulario-quitar",
    (campos) => ({
        "clave-quitar": errorClave(campos["clave-quitar"].value),
        "codigo-quitar": errorCodigo(limpiarCodigo(campos["codigo-quitar"].value))
    }),
    async (campos) => {
        await quitarVerificacion(campos["clave-quitar"].value, limpiarCodigo(campos["codigo-quitar"].value));
        pintarVerificacion(false);
        terminar("Código quitado.");
    });

prepararFormulario("formulario-eliminar",
    (campos) => ({ "clave-eliminar": errorClave(campos["clave-eliminar"].value) }),
    async (campos) => {
        await eliminarCuenta(sesion.id, campos["clave-eliminar"].value);
        cerrarSesion();
        location.replace("login.html?motivo=eliminada");
    });

async function cargar() {
    try {
        pintarUsuario(await obtenerUsuario(sesion.id));

        if (sesion.rol === "ADMIN") {
            const { enabled } = await obtenerVerificacion();
            pintarVerificacion(enabled);
        }
        porId("estado").hidden = true;
        porId("ajustes").hidden = false;
        prepararApartados();
    } catch (error) {
        porId("estado").textContent = explicarError(error, "cuenta");
    }
}

if (sesion) {
    cargar();
}
