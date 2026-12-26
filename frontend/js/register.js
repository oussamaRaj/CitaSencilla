import { iniciarSesion, pedirOtroCodigo, registrar } from "./api.js";
import { destino, paginaPara } from "./destinos.js";
import {
    conBotonOcupado, errorCodigo, errorEmail, limpiarCodigo, limpiarEmail,
    mostrarAviso, mostrarErrores, pedirCodigo, prepararOtroCodigo, prepararVerClave
} from "./forms.js";
import { guardarSesion, leerSesion } from "./session.js";

const sesion = leerSesion();
if (sesion) {
    location.replace(paginaPara(sesion.rol));
}

const formulario = document.getElementById("formulario");
const boton = document.getElementById("enviar");

// Tras crear la cuenta se guarda aquí hasta confirmar el correo
let cuenta = null;

document.getElementById("cambio").href = `login.html?ir=${destino}`;
prepararVerClave();
prepararOtroCodigo(() => pedirOtroCodigo(cuenta.email, cuenta.clave));

// Paso 1: crear la cuenta
async function crearCuenta() {
    const nombre = formulario.nombre.value.trim();
    const email = limpiarEmail(formulario.email.value);
    const clave = formulario.clave.value;

    const correcto = mostrarErrores({
        nombre: nombre ? "" : "Escribe tu nombre.",
        email: errorEmail(email),
        clave: clave.length >= 8 ? "" : "La contraseña debe tener al menos 8 caracteres."
    });
    if (!correcto) {
        return;
    }

    await conBotonOcupado("Creando cuenta…", async () => {
        try {
            await registrar(nombre, email, clave);
            cuenta = { email, clave };
        } catch (error) {
            if (error.estado === 409) {
                mostrarErrores({ email: "Ya hay una cuenta con este correo. Inicia sesión o usa otro." });
            } else {
                mostrarAviso(error.message);
            }
        }
    });

    if (cuenta) {
        for (const campo of ["nombre", "email", "clave"]) {
            formulario[campo].closest(".campo").hidden = true;
        }
        document.querySelector("h1").textContent = "Confirma tu correo";
        document.querySelector(".entrada").textContent = `Escribe el código que hemos enviado a ${email}.`;
        boton.textContent = "Confirmar y entrar";
        pedirCodigo("EMAIL_CODE");
    }
}

// Paso 2: confirmar el correo y entrar
async function confirmarCorreo() {
    const codigo = limpiarCodigo(formulario.codigo.value);
    if (!mostrarErrores({ codigo: errorCodigo(codigo) })) {
        return;
    }

    await conBotonOcupado("Comprobando…", async () => {
        try {
            guardarSesion(await iniciarSesion(cuenta.email, cuenta.clave, { correo: codigo }));
            location.replace(paginaPara(leerSesion().rol));
        } catch (error) {
            if (error.motivo === "EMAIL_CODE") {
                pedirCodigo("EMAIL_CODE", error.message);
            } else {
                mostrarAviso(error.message);
            }
        }
    });
}

formulario.addEventListener("submit", (evento) => {
    evento.preventDefault();
    mostrarAviso("");
    return cuenta ? confirmarCorreo() : crearCuenta();
});
