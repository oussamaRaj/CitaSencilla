// Negocios: lista y ficha de cada uno
import { cambiarDueno, cambiarNegocio, darTiempoGratis, obtenerNegociosAdmin, revisarNegocio } from "./api.js";
import { botonConPregunta, enlaceFila, etiquetaNegocio, explicar, hacer, porId } from "./admin-comun.js";
import { aTexto, diaConAno } from "./dates.js";
import { crearFila, crearGrupo, marcarHecho } from "./filas.js";
import { crear, crearBoton, simplificar, TIPOS } from "./page.js";

const FILTROS = { PENDING: "Pendientes", APPROVED: "Publicados", SUSPENDED: "Suspendidos", REJECTED: "Rechazados", "": "Todos" };

const APROBAR = { texto: "Aprobar", accion: "approve", hecho: "ya está publicado. Hemos escrito a su dueño." };

// Lo que se puede hacer según su estado. Si hay pregunta, se confirma antes
const ACCIONES = {
    PENDING: [APROBAR, {
        texto: "Rechazar",
        accion: "reject",
        pregunta: "¿Rechazar esta solicitud? El negocio no se publicará.",
        conMotivo: true,
        hecho: "queda rechazado. Hemos escrito a su dueño."
    }],
    APPROVED: [{
        texto: "Suspender",
        accion: "suspend",
        pregunta: "¿Suspender este negocio? Dejará de aparecer y no podrá recibir reservas. Las citas que ya tiene no se cancelan.",
        conMotivo: true,
        hecho: "queda suspendido. Hemos escrito a su dueño."
    }],
    SUSPENDED: [{ ...APROBAR, texto: "Volver a publicar", hecho: "vuelve a estar publicado. Hemos escrito a su dueño." }],
    REJECTED: [APROBAR]
};

const SUSCRIPCION = { TRIAL: "Gratis hasta el", ACTIVE: "Pagada hasta el", EXPIRED: "Terminó el" };
const COBRO = { RENEWING: "se cobra sola", CANCELLING: "dada de baja", PAST_DUE: "ha fallado el cobro" };

// Un negocio que nunca se ha aprobado todavía no tiene suscripción
export const describirSuscripcion = ({ status, endsOn, billing }) =>
    status === "FREE" ? "Gratis" : status ? `${SUSCRIPCION[status]} ${diaConAno(endsOn)}${COBRO[billing] ? `, ${COBRO[billing]}` : ""}` : "Empieza al aprobarlo";

// Suspender no toca Stripe
const avisoCobro = ({ accion }, { subscription }) => accion === "suspend" && subscription.billing === "RENEWING"
    ? " Ojo: su suscripción se sigue cobrando. Si va para largo, cancélala en Stripe." : "";

let negocios = [];
let filtro = "PENDING";

export async function cargarNegocios() {
    negocios = await obtenerNegociosAdmin();
    return negocios;
}

export function pintarNegocios() {
    const busqueda = simplificar(porId("buscar-negocio").value.trim());
    const coinciden = negocios.filter((negocio) =>
        simplificar(`${negocio.name} ${negocio.address ?? ""} ${negocio.ownerName} ${negocio.ownerEmail}`).includes(busqueda));
    const visibles = coinciden.filter((negocio) => !filtro || negocio.status === filtro);

    porId("filtros").replaceChildren(...Object.entries(FILTROS).map(([clave, nombre]) => {
        const cantidad = coinciden.filter((negocio) => !clave || negocio.status === clave).length;
        const boton = crearBoton(`${nombre} (${cantidad})`, "opcion", () => {
            filtro = clave;
            pintarNegocios();
            porId("filtros").querySelector("[aria-pressed=true]").focus();
        });
        boton.setAttribute("aria-pressed", String(clave === filtro));
        return boton;
    }));

    porId("lista-negocios").replaceChildren(...visibles.map((negocio) => enlaceFila(
        `#negocio-${negocio.id}`, negocio.name,
        `${TIPOS[negocio.type] ?? TIPOS.OTHER}. ${negocio.ownerName}. ${describirSuscripcion(negocio.subscription)}`,
        etiquetaNegocio(negocio))));
    porId("sin-negocios").hidden = visibles.length > 0;
    porId("sin-negocios").textContent = busqueda ? "Ningún negocio coincide. Prueba en «Todos»." : "No hay negocios aquí.";
}

porId("buscar-negocio").addEventListener("input", () => {
    // Quien busca un negocio concreto no sabe en qué estado está
    filtro = "";
    pintarNegocios();
});

export async function pintarFichaNegocio(id, contenedor) {
    await cargarNegocios();
    const negocio = negocios.find((otro) => otro.id === id);
    if (!negocio) {
        throw new Error("Este negocio ya no existe.");
    }

    const refrescar = () => pintarFichaNegocio(id, contenedor).catch((error) => contenedor.replaceChildren(crear("p", { texto: explicar(error) })));
    const terminar = async (fila, mensaje) => {
        await refrescar();
        marcarHecho(fila, mensaje);
    };
    const fila = (datos) => crearFila(datos, terminar);
    // Una fila que cambia un solo dato del negocio
    const dato = (nombre, titulo, valor, campo = {}) => fila({
        id: nombre,
        titulo,
        valor: campo.opciones ? campo.opciones[valor] : valor,
        boton: valor ? "Cambiar" : "Añadir",
        campos: [{ nombre, titulo, valor, maxlength: 255, ...campo }],
        enviar: async (valores) => {
            await cambiarNegocio(id, { [nombre]: valores[nombre].trim() });
            return "Guardado.";
        }
    });

    const cabecera = crear("div", { clase: "ficha-cabecera" },
        crear("h1", { texto: negocio.name, tabindex: "-1" }), etiquetaNegocio(negocio),
        ...(negocio.statusReason ? [crear("p", { clase: "ficha-motivo" }, crear("b", { texto: "Motivo: " }), negocio.statusReason)] : []));
    const acciones = crear("div", { clase: "opciones" },
        crear("a", { clase: "boton", href: `panel.html?negocio=${id}`, texto: "Abrir su panel" }));
    for (const opcion of ACCIONES[negocio.status]) {
        const accion = (boton, motivo) => hacer(boton, () => revisarNegocio(id, opcion.accion, motivo), `${negocio.name} ${opcion.hecho}`, refrescar);
        acciones.append(opcion.pregunta
            ? botonConPregunta({ ...opcion, pregunta: opcion.pregunta + avisoCobro(opcion, negocio), si: `Sí, ${opcion.texto.toLowerCase()}`, accion }, acciones, cabecera)
            : crearBoton(opcion.texto, "boton boton-claro", (evento) => accion(evento.currentTarget)));
    }
    cabecera.append(acciones);

    const hoy = new Date();
    const { subscription } = negocio;
    contenedor.replaceChildren(cabecera,
        crearGrupo("Datos",
            dato("name", "Nombre", negocio.name, { required: "" }),
            dato("type", "Tipo", negocio.type, { opciones: TIPOS }),
            dato("description", "Descripción", negocio.description, { tipo: "textarea" }),
            dato("address", "Dirección", negocio.address),
            dato("phone", "Teléfono", negocio.phone, { tipo: "tel" })),
        crearGrupo("Dueño y suscripción",
            crear("ul", { clase: "lista-admin" }, enlaceFila(`#usuario-${negocio.ownerId}`, negocio.ownerName, negocio.ownerEmail)),
            fila({
                id: "dueno",
                titulo: "Cambiar de dueño",
                nota: "Pasa el negocio, con sus citas y clientes, a otra cuenta.",
                boton: "Cambiar",
                explicacion: "La otra persona tiene que haberse registrado antes. El dueño actual dejará de ver el panel.",
                campos: [{ nombre: "email", titulo: "Correo del nuevo dueño", tipo: "email", required: "" }],
                guardar: "Cambiar de dueño",
                enviar: async ({ email }) => {
                    await cambiarDueno(id, email);
                    return "Ya es de su nuevo dueño.";
                }
            }),
            fila({
                id: "suscripcion",
                titulo: "Suscripción",
                valor: describirSuscripcion(subscription),
                // Si ya paga, el cobro lo lleva Stripe
                boton: subscription.status && subscription.status !== "FREE" && subscription.billing === "NONE" ? "Dar tiempo gratis" : "",
                explicacion: "Podrá recibir reservas sin pagar hasta ese día, incluido.",
                campos: [{
                    nombre: "date", titulo: "Gratis hasta", tipo: "date", required: "",
                    valor: subscription.endsOn >= aTexto(hoy) ? subscription.endsOn : aTexto(hoy),
                    min: aTexto(hoy), max: aTexto(new Date(hoy.getFullYear() + 1, hoy.getMonth(), hoy.getDate()))
                }],
                enviar: async ({ date }) => {
                    await darTiempoGratis(id, date);
                    return `Gratis hasta el ${diaConAno(date)}.`;
                }
            })));
}
