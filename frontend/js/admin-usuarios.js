// Personas: búsqueda y ficha de cada una
import {
    bloquearUsuario, buscarUsuarios, cambiarCorreoDe, cambiarDatosDe, confirmarCorreoDe, eliminarUsuario,
    enviarCodigoClaveA, obtenerFichaUsuario
} from "./api.js";
import { crearFilaCita } from "./admin-citas.js";
import { AYUDA_MOTIVO, enlaceFila, etiqueta, etiquetaNegocio, explicar, MAX_MOTIVO, porId } from "./admin-comun.js";
import { crearFila, crearGrupo, marcarHecho } from "./filas.js";
import { crear } from "./page.js";

const ROLES = { CLIENTE: "Cliente", BUSINESS_OWNER: "Dueño de negocio", ADMIN: "Administrador" };

const situacion = (usuario) => usuario.blocked ? [etiqueta("Bloqueada", "PENDING")]
    : usuario.emailVerified ? [] : [etiqueta("Correo sin confirmar")];

let consulta = 0;

export async function pintarUsuarios() {
    const esta = ++consulta;
    const texto = porId("buscar-usuario").value.trim();
    const usuarios = await buscarUsuarios(texto);
    if (esta !== consulta) {
        return;
    }
    porId("lista-usuarios").replaceChildren(...usuarios.map((usuario) => enlaceFila(
        `#usuario-${usuario.id}`, usuario.name || usuario.email, `${usuario.email}. ${ROLES[usuario.role]}`, ...situacion(usuario))));
    porId("ayuda-usuarios").textContent = !usuarios.length ? "Nadie coincide con esa búsqueda."
        : usuarios.length === 50 ? "Se muestran 50. Escribe algo más para encontrar a la persona."
            : texto ? "" : "Los últimos en registrarse salen primero.";
}

export function prepararUsuarios(intentar) {
    let espera;
    porId("buscar-usuario").addEventListener("input", () => {
        clearTimeout(espera);
        espera = setTimeout(() => intentar(pintarUsuarios), 250);
    });
}

export async function pintarFichaUsuario(id, contenedor) {
    const { user: usuario, businesses: negocios, appointments: citas } = await obtenerFichaUsuario(id);
    const refrescar = () => pintarFichaUsuario(id, contenedor).catch((error) => contenedor.replaceChildren(crear("p", { texto: explicar(error) })));
    const terminar = async (fila, mensaje) => {
        await refrescar();
        marcarHecho(fila, mensaje);
    };
    const fila = (datos) => crearFila(datos, terminar);
    const esAdmin = usuario.role === "ADMIN";
    const editable = (texto) => esAdmin ? "" : texto;

    contenedor.replaceChildren(
        crear("div", { clase: "ficha-cabecera" },
            crear("h1", { texto: usuario.name || usuario.email, tabindex: "-1" }),
            etiqueta(ROLES[usuario.role]), ...situacion(usuario),
            ...(esAdmin ? [crear("p", { clase: "suave", texto: "Las cuentas de administrador se cambian desde sus propios Ajustes." })] : [])),
        crearGrupo("Datos",
            fila({
                id: "nombre",
                titulo: "Nombre",
                valor: usuario.name,
                boton: editable("Cambiar"),
                campos: [{ nombre: "name", titulo: "Nombre", valor: usuario.name, maxlength: 80, required: "" }],
                enviar: async ({ name }) => {
                    await cambiarDatosDe(id, name, usuario.phone ?? "");
                    return "Nombre guardado.";
                }
            }),
            fila({
                id: "telefono",
                titulo: "Teléfono",
                valor: usuario.phone,
                boton: editable(usuario.phone ? "Cambiar" : "Añadir"),
                campos: [{ nombre: "phone", titulo: "Teléfono", tipo: "tel", valor: usuario.phone, maxlength: 20 }],
                enviar: async ({ phone }) => {
                    await cambiarDatosDe(id, usuario.name, phone);
                    return "Teléfono guardado.";
                }
            })),
        crearGrupo("Acceso",
            fila({
                id: "correo",
                titulo: "Correo",
                valor: usuario.email,
                boton: editable("Cambiar"),
                explicacion: "Compruébalo antes con la persona. Al entrar se le pedirá un código que llegará al correo nuevo, y avisaremos al anterior.",
                campos: [{ nombre: "email", titulo: "Correo nuevo", tipo: "email", maxlength: 255, required: "" }],
                guardar: "Cambiar correo",
                enviar: async ({ email }) => {
                    await cambiarCorreoDe(id, email);
                    return "Correo cambiado. Tiene que confirmarlo al entrar.";
                }
            }),
            ...(usuario.emailVerified ? [] : [fila({
                id: "confirmar",
                titulo: "Confirmación del correo",
                valor: "Sin confirmar",
                boton: editable("Dar por bueno"),
                explicacion: "Hazlo solo si has comprobado que el correo es suyo, por ejemplo porque te ha escrito desde él.",
                guardar: "Dar por bueno",
                enviar: async () => {
                    await confirmarCorreoDe(id);
                    return "Correo confirmado. Ya puede entrar.";
                }
            })]),
            fila({
                id: "clave",
                titulo: "Contraseña",
                nota: "Nadie puede verla, tampoco tú.",
                boton: usuario.blocked ? "" : editable("Enviar código"),
                explicacion: "Le llegará un código a su correo. Dile que entre en «¿Has olvidado la contraseña?» y lo escriba. También se quita la espera si ha fallado muchas veces.",
                guardar: "Enviar código",
                enviar: async () => {
                    await enviarCodigoClaveA(id);
                    return `Código enviado a ${usuario.email}.`;
                }
            }),
            fila({
                id: "bloqueo",
                titulo: "Acceso a la cuenta",
                valor: usuario.blocked ? "Bloqueado" : "Permitido",
                boton: editable(usuario.blocked ? "Desbloquear" : "Bloquear"),
                peligro: !usuario.blocked,
                explicacion: usuario.blocked ? "Podrá volver a entrar."
                    : `Saldrá de la web al momento y no podrá entrar. Sus citas no se cancelan.${negocios.length ? " Su negocio sigue publicado: si hace falta, suspéndelo aparte." : ""}`,
                campos: usuario.blocked ? [] : [{ nombre: "motivo", titulo: "Motivo", tipo: "textarea", ayuda: AYUDA_MOTIVO, maxlength: MAX_MOTIVO, required: "" }],
                guardar: usuario.blocked ? "Desbloquear" : "Bloquear la cuenta",
                enviar: async ({ motivo }) => {
                    await bloquearUsuario(id, !usuario.blocked, motivo);
                    return usuario.blocked ? "Ya puede entrar. Le hemos escrito." : "Cuenta bloqueada. Le hemos escrito.";
                }
            }),
            ...(esAdmin ? [] : [fila({
                id: "eliminar",
                titulo: "Eliminar la cuenta",
                nota: "Borra sus datos y cancela sus citas pendientes.",
                boton: "Eliminar",
                peligro: true,
                explicacion: `No se puede deshacer. Se borrarán los datos de ${usuario.name || usuario.email}.`,
                guardar: "Eliminar para siempre",
                enviar: async () => {
                    await eliminarUsuario(id);
                    return "Cuenta eliminada.";
                }
            })])),
        ...(negocios.length ? [crearGrupo("Sus negocios", crear("ul", { clase: "lista-admin" },
            ...negocios.map((negocio) => enlaceFila(`#negocio-${negocio.id}`, negocio.name, negocio.address ?? "", etiquetaNegocio(negocio)))))] : []),
        crearGrupo("Sus citas", citas.length
            ? crear("ul", { clase: "agenda-lista" }, ...citas.map((cita) => crearFilaCita(cita, refrescar, true)))
            : crear("p", { clase: "suave", texto: "No ha pedido ninguna." })));
}
