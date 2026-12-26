// Panel: los servicios que ofrece el negocio. El formulario se abre en la propia fila
import { cambiarServicio, crearServicio, eliminarServicio, obtenerServicios } from "./api.js";
import { conBotonOcupado, mostrarAviso, mostrarErrores } from "./forms.js";
import { crear, crearBoton, explicarError, precio } from "./page.js";

const porId = (id) => document.getElementById(id);
const formulario = porId("formulario");
const lista = porId("lista-servicios");
const quitar = porId("eliminar-servicio");

let negocioId;
let alCambiar;
let editado = null;   // El servicio que se cambia. Null: es uno nuevo
let botonAbierto;

const enEuros = (importe) => Number(importe).toFixed(2).replace(".00", "").replace(".", ",");

function crearFila(servicio) {
    const editar = crearBoton("Editar", "boton-texto", () => abrir(servicio, fila, editar));
    editar.setAttribute("aria-label", `Editar ${servicio.name}`);
    const fila = crear("div", { clase: "fila-servicio", id: `servicio-${servicio.id}` },
        crear("div", {},
            crear("b", { texto: servicio.name }),
            ...(servicio.description ? [crear("span", { clase: "suave", texto: servicio.description })] : [])),
        crear("span", { clase: "servicio-minutos", texto: `${servicio.durationMinutes} min` }),
        crear("span", { texto: precio(servicio.price) }),
        editar);
    return fila;
}

// Vuelve a su sitio antes de pintar la lista: si no, desaparecería con ella
export function cerrarServicio(volver = false) {
    formulario.hidden = true;
    lista.before(formulario);
    for (const fila of lista.children) {
        fila.hidden = false;
    }
    if (volver) {
        botonAbierto?.focus();
    }
}

function abrir(servicio, fila, boton) {
    cerrarServicio();
    editado = servicio;
    botonAbierto = boton;
    mostrarAviso("");
    formulario.reset();
    mostrarErrores({ nombre: "", duracion: "", precio: "", descripcion: "" });
    porId("titulo-formulario").textContent = servicio ? `Editar ${servicio.name}` : "Nuevo servicio";
    quitar.hidden = !servicio;
    quitar.textContent = "Dejar de ofrecerlo";
    porId("quitar-ayuda").hidden = true;

    if (servicio) {
        formulario.nombre.value = servicio.name;
        formulario.descripcion.value = servicio.description ?? "";
        formulario.duracion.value = servicio.durationMinutes;
        formulario.precio.value = enEuros(servicio.price);
        fila.after(formulario);
        fila.hidden = true;
    }
    formulario.hidden = false;
    formulario.nombre.focus();
}

/** Devuelve los servicios y los pinta. */
export async function cargarServicios(negocio) {
    negocioId = negocio;
    const servicios = await obtenerServicios(negocioId);
    cerrarServicio();
    lista.hidden = servicios.length === 0;
    lista.replaceChildren(...servicios.map(crearFila));
    return servicios;
}

// Hace el cambio y, si falla, lo escrito se queda para volver a intentarlo
async function hacer(accion, mensaje) {
    mostrarAviso("");
    try {
        await accion();
        await alCambiar();
        mostrarAviso(mensaje, true);
    } catch (error) {
        mostrarAviso(explicarError(error, "panel"));
    }
    porId("aviso").scrollIntoView({ block: "center" });
}

async function guardar(evento) {
    evento.preventDefault();
    const nombre = formulario.nombre.value.trim();
    const duracion = formulario.duracion.value.trim();
    const importe = formulario.precio.value.trim().replace(",", ".");

    if (!mostrarErrores({
        nombre: nombre ? "" : "Escribe el nombre del servicio.",
        duracion: /^\d{1,3}$/.test(duracion) && Number(duracion) > 0 && Number(duracion) <= 720 ? "" : "Escribe los minutos con números. Por ejemplo, 30.",
        precio: /^\d{1,5}(\.\d{1,2})?$/.test(importe) ? "" : "Escribe el precio con números. Por ejemplo, 15 o 22,50."
    })) {
        return;
    }

    const datos = { name: nombre, description: formulario.descripcion.value.trim(), durationMinutes: Number(duracion), price: Number(importe) };
    await conBotonOcupado("Guardando…", () => hacer(
        () => editado ? cambiarServicio(editado.id, datos) : crearServicio(negocioId, datos),
        editado ? `Guardado: ${nombre}.` : `Añadido: ${nombre}.`));
}

// Pide confirmación en el mismo botón: el segundo clic lo quita
async function pedirQuitar() {
    if (porId("quitar-ayuda").hidden) {
        quitar.textContent = "Sí, dejar de ofrecerlo";
        porId("quitar-ayuda").hidden = false;
        return;
    }
    quitar.disabled = true;
    await hacer(() => eliminarServicio(editado.id), `Ya no ofreces ${editado.name}.`);
    quitar.disabled = false;
}

/** cambiado() se llama después de cada cambio y tiene que volver a cargar los servicios. */
export function prepararServicios(cambiado) {
    alCambiar = cambiado;
    porId("nuevo-servicio").addEventListener("click", (evento) => abrir(null, null, evento.currentTarget));
    formulario.addEventListener("submit", guardar);
    porId("cerrar-formulario").addEventListener("click", () => cerrarServicio(true));
    quitar.addEventListener("click", pedirQuitar);
}
