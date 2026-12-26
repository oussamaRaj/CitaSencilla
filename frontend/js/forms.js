// Funciones que comparten los formularios de registro e inicio de sesión

const EMAIL = /^[A-Za-z0-9+_.-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;

export const limpiarEmail = (email) => email.trim().toLowerCase();

export function errorEmail(email) {
    if (!email) {
        return "Escribe tu correo electrónico.";
    }
    return EMAIL.test(email) ? "" : "Revisa el correo. Debe ser como ana@ejemplo.com.";
}

// errores: { idDelCampo: "mensaje" }, con "" si el campo está bien.
// Devuelve true si no hay ninguno; si hay, lleva el cursor al primero.
export function mostrarErrores(errores) {
    let primero = null;

    for (const [id, mensaje] of Object.entries(errores)) {
        const campo = document.getElementById(id);
        campo.setAttribute("aria-invalid", String(Boolean(mensaje)));
        document.getElementById(`${id}-error`).textContent = mensaje;

        if (mensaje && !primero) {
            primero = campo;
        }
    }

    primero?.focus();
    return !primero;
}

export function mostrarAviso(mensaje, informativo = false) {
    const aviso = document.getElementById("aviso");
    aviso.textContent = mensaje;
    aviso.classList.toggle("aviso-info", informativo);
    aviso.hidden = !mensaje;
}

export function prepararVerClave() {
    const boton = document.getElementById("ver-clave");
    const campo = document.getElementById("clave");

    boton.addEventListener("click", () => {
        const visible = campo.type === "password";
        campo.type = visible ? "text" : "password";
        boton.textContent = visible ? "Ocultar" : "Mostrar";
    });
}

// Quita los espacios: muchas aplicaciones muestran el código como "123 456"
export const limpiarCodigo = (codigo) => codigo.replace(/\s/g, "");
export const errorCodigo = (codigo, cifras = 6) =>
    /^\d+$/.test(codigo) && codigo.length === cifras ? "" : `Escribe las ${cifras} cifras del código.`;

const AYUDA_CODIGO = {
    EMAIL_CODE: "Te lo hemos enviado por correo. Si no lo ves, mira en la carpeta de spam.",
    TWO_FACTOR: "Las 6 cifras que muestra la aplicación de tu móvil."
};

// Enseña el campo del código. La primera vez solo lo muestra; si ya estaba, el código no valía.
export function pedirCodigo(motivo, mensaje) {
    const campo = document.getElementById("campo-codigo");
    const codigo = document.getElementById("codigo");
    const repetido = !campo.hidden && campo.dataset.motivo === motivo;

    document.getElementById("codigo-ayuda").textContent = AYUDA_CODIGO[motivo];
    document.getElementById("otro-codigo").hidden = motivo !== "EMAIL_CODE";
    campo.dataset.motivo = motivo;
    campo.hidden = false;
    mostrarErrores({ codigo: repetido ? mensaje : "" });
    codigo.value = "";
    codigo.focus();
}

// enviar: función que pide el correo. El botón queda bloqueado un minuto para no mandar varios seguidos.
export function prepararOtroCodigo(enviar) {
    const boton = document.getElementById("otro-codigo");

    boton.addEventListener("click", async () => {
        boton.disabled = true;
        try {
            await enviar();
            mostrarAviso("Te hemos enviado otro código. El anterior ya no vale.", true);
            setTimeout(() => { boton.disabled = false; }, 60000);
        } catch (error) {
            mostrarAviso(error.message);
            boton.disabled = false;
        }
    });
}

// Bloquea el botón mientras se envía para no mandar el formulario dos veces
export async function conBotonOcupado(texto, accion, boton = document.getElementById("enviar")) {
    const original = boton.textContent;
    boton.disabled = true;
    boton.textContent = texto;

    try {
        await accion();
    } finally {
        boton.disabled = false;
        boton.textContent = original;
    }
}
