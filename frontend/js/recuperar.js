// Contraseña olvidada: primero se pide el código y después se pone la contraseña nueva
import { pedirCodigoRecuperacion, recuperarClave } from "./api.js";
import {
    conBotonOcupado, errorCodigo, errorEmail, limpiarCodigo, limpiarEmail,
    mostrarAviso, mostrarErrores, pedirCodigo, prepararOtroCodigo, prepararVerClave
} from "./forms.js";

const formulario = document.getElementById("formulario");
const boton = document.getElementById("enviar");
// Más largo que los demás: se puede pedir sin saber nada de la cuenta
const CIFRAS = 8;
let email = "";

prepararVerClave();
prepararOtroCodigo(() => pedirCodigoRecuperacion(email));

async function pedir() {
    const escrito = limpiarEmail(formulario.email.value);
    if (!mostrarErrores({ email: errorEmail(escrito) })) {
        return;
    }

    await conBotonOcupado("Enviando…", async () => {
        try {
            await pedirCodigoRecuperacion(escrito);
            email = escrito;
        } catch (error) {
            mostrarAviso(error.message);
        }
    });

    if (email) {
        formulario.email.closest(".campo").hidden = true;
        document.getElementById("campo-clave").hidden = false;
        // No se dice si el correo tiene cuenta, para no dar pistas a otras personas
        document.querySelector(".entrada").textContent = `Si ${email} tiene cuenta en CitaSencilla, recibirá un código en unos segundos.`;
        boton.textContent = "Cambiar contraseña";
        pedirCodigo("EMAIL_CODE");
    }
}

async function cambiar() {
    const codigo = limpiarCodigo(formulario.codigo.value);
    const clave = formulario.clave.value;

    if (!mostrarErrores({
        codigo: errorCodigo(codigo, CIFRAS),
        clave: clave.length >= 8 ? "" : "La contraseña debe tener al menos 8 caracteres."
    })) {
        return;
    }

    await conBotonOcupado("Cambiando…", async () => {
        try {
            await recuperarClave(email, codigo, clave);
            location.replace("login.html?motivo=clave");
        } catch (error) {
            mostrarAviso(error.message);
        }
    });
}

formulario.addEventListener("submit", (evento) => {
    evento.preventDefault();
    mostrarAviso("");
    return email ? cambiar() : pedir();
});
