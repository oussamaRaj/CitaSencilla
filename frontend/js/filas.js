// Filas con un dato y su botón, como en Ajustes. Solo hay una abierta. Las usan administración y el panel
import { mostrarAviso } from "./forms.js";
import { crear, crearBoton, explicarError } from "./page.js";

let cerrarAbierta = () => {};

function crearCampo(fila, { nombre, titulo, tipo = "text", valor = "", opciones, ayuda, ...atributos }) {
    const id = `${fila}-${nombre}`;
    const campo = opciones
        ? crear("select", { id, name: nombre }, ...Object.entries(opciones).map(([clave, texto]) => crear("option", { value: clave, texto })))
        : crear(tipo === "textarea" ? "textarea" : "input", { id, name: nombre, ...(tipo === "textarea" ? { rows: 3 } : { type: tipo }), autocomplete: "off", ...atributos });
    campo.value = valor ?? "";
    return crear("div", { clase: "campo" },
        crear("label", { for: id, texto: titulo }), campo,
        ...(ayuda ? [crear("span", { clase: "ayuda", texto: ayuda })] : []));
}

/**
 * nota: texto que explica la fila cuando no hay un valor que enseñar.
 * campos: los que se piden al abrirla. enviar(valores) hace el cambio y devuelve el mensaje.
 * alTerminar(id, mensaje) vuelve a pintar la ficha y llama a marcarHecho.
 * destino: página a la que se vuelve si la sesión ha caducado.
 */
export function crearFila({ id, titulo, valor, nota, boton, peligro, explicacion, campos = [], guardar = "Guardar", enviar }, alTerminar, destino = "admin") {
    const fila = crear("div", { clase: "ajuste", id: `fila-${id}` },
        crear("h3", { texto: titulo }),
        crear("p", { clase: valor ? "ajuste-valor" : "ajuste-valor vacio", texto: valor || nota || "Sin indicar" }));
    if (!boton) {
        return fila;
    }

    const panel = crear("div", { clase: "ajuste-panel" });
    panel.hidden = true;
    const abrir = crearBoton(boton, `boton-texto${peligro ? " boton-peligro" : ""}`, () => {
        cerrarAbierta();
        const formulario = crear("form", {},
            ...(explicacion ? [crear("p", { clase: "suave", texto: explicacion })] : []),
            ...campos.map((campo) => crearCampo(id, campo)),
            crear("div", { clase: "ajuste-botones" },
                crear("button", { type: "submit", clase: `boton${peligro ? " boton-si" : ""}`, texto: guardar }),
                crearBoton("Cancelar", "boton-texto", () => {
                    cerrarAbierta();
                    abrir.focus();
                })));

        formulario.addEventListener("submit", async (evento) => {
            evento.preventDefault();
            formulario.querySelector(".aviso")?.remove();
            const enviarBoton = formulario.querySelector("[type=submit]");
            enviarBoton.disabled = true;
            try {
                const mensaje = await enviar(Object.fromEntries(new FormData(formulario)));
                cerrarAbierta();
                await alTerminar(id, mensaje);
            } catch (error) {
                formulario.prepend(crear("p", { clase: "aviso", role: "alert", texto: explicarError(error, destino) }));
                enviarBoton.disabled = false;
            }
        });

        panel.replaceChildren(formulario);
        panel.hidden = false;
        abrir.setAttribute("aria-expanded", "true");
        fila.querySelector(".ajuste-hecho").textContent = "";
        cerrarAbierta = () => {
            panel.replaceChildren();
            panel.hidden = true;
            abrir.setAttribute("aria-expanded", "false");
            cerrarAbierta = () => {};
        };
        formulario.querySelector("input, select, textarea, button").focus();
    });
    abrir.dataset.abrir = "";
    abrir.setAttribute("aria-expanded", "false");
    abrir.setAttribute("aria-label", `${boton}: ${titulo.toLowerCase()}`);
    fila.append(abrir, crear("p", { clase: "ajuste-hecho", role: "status" }), panel);
    return fila;
}

export function marcarHecho(id, mensaje) {
    mostrarAviso("");
    const fila = document.getElementById(`fila-${id}`);
    const hecho = fila?.querySelector(".ajuste-hecho");
    if (hecho) {
        hecho.textContent = mensaje;
        fila.querySelector("[data-abrir]").focus();
    } else {
        mostrarAviso(mensaje, true);
    }
}

export const crearGrupo = (titulo, ...contenido) =>
    crear("section", { clase: "ajustes-grupo" }, crear("h2", { texto: titulo }), ...contenido);
