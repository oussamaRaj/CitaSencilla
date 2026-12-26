// Piezas que comparten los apartados de administración
import { mostrarAviso } from "./forms.js";
import { crear, crearBoton, explicarError } from "./page.js";

export const porId = (id) => document.getElementById(id);

export const ESTADOS_NEGOCIO = { PENDING: "Pendiente", APPROVED: "Publicado", SUSPENDED: "Suspendido", REJECTED: "Rechazado" };
// Mismos colores que las citas
const COLOR = { APPROVED: "CONFIRMED", PENDING: "PENDING" };

export const etiqueta = (texto, estado = "") =>
    crear("span", { clase: "etiqueta", "data-estado": COLOR[estado] ?? estado, texto });

export const etiquetaNegocio = ({ status }) => etiqueta(ESTADOS_NEGOCIO[status], status);

// Fila de una lista que lleva a una ficha
export function enlaceFila(href, titulo, detalle, ...resto) {
    return crear("li", {}, crear("a", { clase: "fila-admin", href },
        crear("span", { clase: "fila-admin-texto" }, crear("b", { texto: titulo }), crear("span", { clase: "suave", texto: detalle })),
        ...resto));
}

export const explicar = (error) => explicarError(error, "admin");

// Hace algo desde un botón. Después se llama siempre a refrescar: puede que otra persona lo cambiara antes
export async function hacer(boton, accion, mensaje, refrescar) {
    boton.disabled = true;
    let texto = mensaje;
    let correcto = true;
    try {
        await accion();
    } catch (error) {
        texto = explicar(error);
        correcto = false;
    }
    await refrescar();
    mostrarAviso(texto, correcto);
    porId("aviso").scrollIntoView({ block: "center" });
}

const MIN_MOTIVO = 10;
export const MAX_MOTIVO = 500;
export const AYUDA_MOTIVO = "Di el hecho concreto y cómo puede arreglarlo. Le llega por correo tal como lo escribas.";

function crearMotivo() {
    const texto = crear("textarea", { id: "motivo", rows: "3", maxlength: MAX_MOTIVO, "aria-describedby": "motivo-ayuda motivo-error" });
    const error = crear("span", { clase: "error", id: "motivo-error", role: "alert" });
    const campo = crear("div", { clase: "campo" },
        crear("label", { for: "motivo", texto: "Motivo" }), texto,
        crear("span", { clase: "ayuda", id: "motivo-ayuda", texto: AYUDA_MOTIVO }), error);
    const leer = () => {
        const motivo = texto.value.trim();
        const falta = motivo.length < MIN_MOTIVO;
        error.textContent = falta ? "Explica el motivo con unas palabras más." : "";
        texto.setAttribute("aria-invalid", String(falta));
        if (falta) {
            texto.focus();
        }
        return falta ? "" : motivo;
    };
    return { campo, texto, leer };
}

/**
 * Botón que pregunta antes. donde: elemento en el que se pone la pregunta.
 * conMotivo: hay que escribir por qué, y se pasa a accion(boton, motivo).
 */
export function botonConPregunta({ texto, pregunta, si, no = "Volver", conMotivo, accion }, acciones, donde) {
    const boton = crearBoton(texto, "boton boton-claro boton-peligro", () => {
        const motivo = conMotivo && crearMotivo();
        const caja = crear("div", { clase: "confirmar", role: motivo ? "group" : "alert" },
            crear("p", { texto: pregunta }),
            ...(motivo ? [motivo.campo] : []),
            crearBoton(si, "boton boton-si", (evento) => {
                const boton = evento.currentTarget;
                const escrito = motivo?.leer();
                if (!motivo || escrito) {
                    accion(boton, escrito);
                }
            }),
            crearBoton(no, "boton boton-claro", () => {
                caja.remove();
                acciones.hidden = false;
                boton.focus();
            }));
        acciones.hidden = true;
        donde.append(caja);
        motivo?.texto.focus();
    });
    return boton;
}
