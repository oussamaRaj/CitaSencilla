import { obtenerNegocios } from "./api.js";
import { aparecer, crear, crearBoton, exigirSesion, explicarError, simplificar, TIPOS } from "./page.js";
import { recuperarTipo } from "./session.js";

const estado = document.getElementById("estado");
const lista = document.getElementById("negocios");
const filtros = document.getElementById("tipos");
const buscador = document.getElementById("buscar");

let negocios = [];
let tipoElegido = "";

function crearIcono(tipo) {
    const SVG = "http://www.w3.org/2000/svg";
    const icono = document.createElementNS(SVG, "svg");
    const dibujo = document.createElementNS(SVG, "use");
    dibujo.setAttribute("href", `../assets/img/iconos.svg#${tipo in TIPOS ? tipo : "OTHER"}`);
    icono.setAttribute("class", "negocio-icono");
    icono.setAttribute("aria-hidden", "true");
    icono.append(dibujo);
    return icono;
}

function crearNegocio(negocio) {
    return crear("li", { clase: "negocio", "data-tipo": negocio.type },
        crearIcono(negocio.type),
        crear("div", { clase: "negocio-datos" },
            crear("h2", { texto: negocio.name }),
            crear("p", { texto: TIPOS[negocio.type] ?? TIPOS.OTHER }),
            crear("p", { clase: "suave", texto: negocio.address ?? "" }),
            crear("p", { clase: "negocio-descripcion", texto: negocio.description ?? "" }),
            crear("a", {
                clase: "boton",
                texto: "Reservar",
                href: `reserva.html?negocio=${negocio.id}`,
                "aria-label": `Reservar en ${negocio.name}`
            })
        )
    );
}

function pintarLista() {
    const busqueda = simplificar(buscador.value.trim());
    const visibles = negocios.filter((negocio) =>
        (!tipoElegido || negocio.type === tipoElegido) && simplificar(`${negocio.name} ${negocio.address ?? ""}`).includes(busqueda));

    lista.replaceChildren(...visibles.map(crearNegocio));
    estado.hidden = visibles.length > 0;
    estado.textContent = negocios.length
        ? "No hay negocios con esa búsqueda. Prueba con otro nombre u otra ciudad, o elige «Todos»."
        : "Todavía no hay negocios disponibles.";
}

// Solo se ofrecen los tipos de los que hay algún negocio
function pintarFiltros() {
    const presentes = Object.keys(TIPOS).filter((tipo) => negocios.some((negocio) => negocio.type === tipo));

    filtros.hidden = presentes.length < 2;
    filtros.replaceChildren(...["", ...presentes].map((tipo) => {
        const boton = crearBoton(TIPOS[tipo] ?? "Todos", "opcion", () => {
            tipoElegido = tipo;
            for (const otro of filtros.children) {
                otro.setAttribute("aria-pressed", String(otro === boton));
            }
            pintarLista();
        });
        boton.setAttribute("aria-pressed", String(tipo === tipoElegido));
        return boton;
    }));
}

async function cargar() {
    try {
        negocios = await obtenerNegocios();
        // Si en la portada eligió un tipo del que no hay negocios, se enseñan todos
        const recordado = recuperarTipo();
        tipoElegido = negocios.some((negocio) => negocio.type === recordado) ? recordado : "";
        pintarFiltros();
        pintarLista();
        aparecer(filtros, lista);
    } catch (error) {
        estado.textContent = explicarError(error, "negocios");
    }
}

buscador.addEventListener("input", pintarLista);

if (exigirSesion("negocios")) {
    cargar();
}
