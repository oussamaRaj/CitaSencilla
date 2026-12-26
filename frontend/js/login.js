import { iniciarSesion, pedirOtroCodigo } from "./api.js";
import { destino, motivo, paginaPara } from "./destinos.js";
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
const campoCodigo = document.getElementById("campo-codigo");

document.getElementById("cambio").href = `register.html?ir=${destino}`;
prepararVerClave();
prepararOtroCodigo(() => pedirOtroCodigo(limpiarEmail(formulario.email.value), formulario.clave.value));

if (motivo === "creada") {
    mostrarAviso("Tu cuenta está creada. Inicia sesión para seguir.", true);
} else if (motivo === "clave") {
    mostrarAviso("Contraseña cambiada. Inicia sesión con la nueva.", true);
} else if (motivo === "eliminada") {
    mostrarAviso("Tu cuenta y tus datos se han eliminado.", true);
} else if (motivo === "caducada") {
    mostrarAviso("Tu sesión ha caducado. Inicia sesión otra vez.", true);
}

// El código es de una cuenta concreta: con otro correo se empieza de nuevo
formulario.email.addEventListener("input", () => {
    campoCodigo.hidden = true;
    delete campoCodigo.dataset.motivo;
});

formulario.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    mostrarAviso("");

    const email = limpiarEmail(formulario.email.value);
    const clave = formulario.clave.value;
    const codigo = limpiarCodigo(formulario.codigo.value);

    if (!mostrarErrores({
        email: errorEmail(email),
        clave: clave ? "" : "Escribe tu contraseña.",
        codigo: campoCodigo.hidden ? "" : errorCodigo(codigo)
    })) {
        return;
    }

    await conBotonOcupado("Entrando…", async () => {
        try {
            guardarSesion(await iniciarSesion(email, clave, {
                correo: campoCodigo.dataset.motivo === "EMAIL_CODE" ? codigo : undefined,
                movil: campoCodigo.dataset.motivo === "TWO_FACTOR" ? codigo : undefined
            }));
            location.replace(paginaPara(leerSesion().rol));
        } catch (error) {
            if (error.motivo && error.motivo !== "BLOCKED") {
                pedirCodigo(error.motivo, error.message);
                return;
            }
            mostrarAviso(error.estado === 401 && !error.motivo
                ? "El correo o la contraseña no son correctos."
                : error.message);
        }
    });
});
