// Panel: los clientes de un negocio y el historial de cada uno. Se calculan a partir de sus citas
import { aFecha, diaConAno, diaLargo, horaCorta } from "./dates.js";
import { crear, crearBoton, simplificar } from "./page.js";

const porId = (id) => document.getElementById(id);
const cuando = (cita) => aFecha(cita.appointmentDate, cita.startTime);

// Las últimas 9 cifras: el mismo teléfono con y sin +34
const cifras = (telefono) => telefono?.replace(/\D/g, "").slice(-9);

// El teléfono es opcional: sin él no se pinta nada
export const enlaceTelefono = (telefono) =>
    telefono ? [crear("a", { clase: "telefono", href: `tel:${telefono}`, texto: telefono })] : [];

// A quien ha llamado se le reconoce por el teléfono. Si no lo dio, por el nombre, siempre que solo haya una persona así
function identificar(citas) {
    const conCuenta = new Map(citas.filter((cita) => cita.clientId && cita.clientPhone)
        .map((cita) => [cifras(cita.clientPhone), cita.clientId]));
    const segura = (cita) => cita.clientId ?? conCuenta.get(cifras(cita.clientPhone)) ?? cifras(cita.clientPhone);

    const porNombre = new Map();
    for (const cita of citas) {
        const nombre = simplificar(cita.clientName);
        porNombre.set(nombre, (porNombre.get(nombre) ?? new Set()).add(segura(cita)));
    }
    return (cita) => {
        const nombre = simplificar(cita.clientName);
        const [unica, ...otras] = [...porNombre.get(nombre)].filter(Boolean);
        return segura(cita) ?? (otras.length ? nombre : unica ?? nombre);
    };
}

/** citas: ordenadas por fecha. */
export function agruparClientes(citas) {
    const ahora = new Date();
    const clientes = new Map();
    const claveDe = identificar(citas);

    for (const cita of citas) {
        const clave = claveDe(cita);
        const cliente = clientes.get(clave) ?? { clave, nombre: cita.clientName, visitas: 0, canceladas: 0, faltas: 0, citas: [] };
        clientes.set(clave, cliente);
        cliente.telefono ??= cita.clientPhone;
        cliente.citas.push(cita);

        if (cita.status === "CANCELLED") {
            cliente.canceladas += 1;
        } else if (cita.status === "NO_SHOW") {
            cliente.faltas += 1;
        } else if (cita.status === "COMPLETED" || cuando(cita) <= ahora) {
            cliente.visitas += 1;
            cliente.ultima = cita;
        } else {
            cliente.proxima ??= cita;
        }
    }
    return [...clientes.values()].sort((a, b) => a.nombre.localeCompare(b.nombre, "es"));
}

function describirCliente({ proxima, ultima, faltas }) {
    if (proxima) {
        return `Próxima cita: ${diaLargo(proxima.appointmentDate)}, ${horaCorta(proxima.startTime)}`;
    }
    return ultima ? `Última visita: ${diaLargo(ultima.appointmentDate)}` : faltas ? "No vino a su cita" : "Canceló su cita";
}

const contar = (cantidad, uno, varios) => cantidad === 1 ? `1 ${uno}` : `${cantidad} ${varios}`;

const contarVisitas = ({ visitas, proxima }) =>
    visitas ? contar(visitas, "visita", "visitas") : proxima ? "Primera visita" : "Sin visitas";

// Las canceladas y las faltas solo interesan si hay alguna
const resumir = (cliente) => [
    contarVisitas(cliente),
    ...(cliente.canceladas && (cliente.visitas || cliente.proxima || cliente.faltas) ? [contar(cliente.canceladas, "cancelada", "canceladas")] : []),
    ...(cliente.faltas ? [contar(cliente.faltas, "vez no vino", "veces no vino")] : [])
].join(", ");

function estadoDe(cita) {
    if (cita.status === "CANCELLED") {
        return "Cancelada";
    }
    if (cita.status === "COMPLETED") {
        return "Atendida";
    }
    if (cita.status === "NO_SHOW") {
        return "No vino";
    }
    return cuando(cita) <= new Date() ? "Pasada" : cita.status === "PENDING" ? "Por confirmar" : "Confirmada";
}

function crearHistorial(cliente, alAnadir) {
    return [
        crear("ul", { clase: "historial" }, ...[...cliente.citas].reverse().map((cita) =>
            crear("li", { "data-estado": cita.status },
                crear("time", { datetime: cita.appointmentDate, texto: `${diaConAno(cita.appointmentDate)}, ${horaCorta(cita.startTime)}` }),
                crear("span", { texto: `${cita.offeredServiceName}${cita.professionalName ? ` con ${cita.professionalName}` : ""}` }),
                crear("span", { clase: "suave", texto: estadoDe(cita) })))),
        ...(alAnadir ? [crearBoton("Añadir cita", "boton boton-claro", () => alAnadir(cliente))] : [])
    ];
}

function crearFila(cliente, alAnadir) {
    const historial = crear("div", { clase: "cliente-historial", id: `historial-${cliente.citas[0].id}` });
    historial.hidden = true;
    const ver = crearBoton("Historial", "boton-texto", () => {
        const abrir = historial.hidden;
        historial.replaceChildren(...(abrir ? crearHistorial(cliente, alAnadir) : []));
        historial.hidden = !abrir;
        ver.setAttribute("aria-expanded", String(abrir));
        ver.textContent = abrir ? "Cerrar" : "Historial";
    });
    ver.setAttribute("aria-expanded", "false");
    ver.setAttribute("aria-controls", historial.id);
    ver.setAttribute("aria-label", `Historial de ${cliente.nombre}`);

    return crear("li", { clase: "cita cliente" },
        crear("b", { clase: "cita-fecha", texto: cliente.nombre }),
        crear("span", { clase: "cita-datos", texto: describirCliente(cliente) }),
        ...enlaceTelefono(cliente.telefono),
        crear("span", { clase: "suave", texto: resumir(cliente) }),
        ver, historial);
}

/** alAnadir(cliente): si está, el historial tiene un botón para darle otra cita. */
export function pintarClientes(citas, alAnadir) {
    const escrito = porId("buscar-cliente").value.trim();
    const busqueda = simplificar(escrito);
    const numeros = escrito.replace(/\D/g, "");
    const clientes = agruparClientes(citas);
    const visibles = clientes.filter(({ nombre, telefono }) => simplificar(nombre).includes(busqueda)
        || (numeros.length >= 3 && !/[a-z]/.test(busqueda) && telefono?.replace(/\D/g, "").includes(numeros)));

    porId("lista-clientes").replaceChildren(...visibles.map((cliente) => crearFila(cliente, alAnadir)));
    porId("estado-clientes").hidden = visibles.length > 0;
    porId("estado-clientes").textContent = clientes.length
        ? "Ningún cliente tiene ese nombre o teléfono."
        : "Aquí verás a tus clientes cuando tengan su primera cita.";
}
