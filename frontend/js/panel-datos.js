// Panel del dueño: nombre, dirección y demás datos que ven los clientes
import { cambiarNegocio } from "./api.js";
import { crearFila, marcarHecho } from "./filas.js";
import { TIPOS } from "./page.js";

const DATOS = [
    { nombre: "name", titulo: "Nombre", autocomplete: "organization", required: "", ayuda: "También es el que sale en los correos de tus citas." },
    { nombre: "type", titulo: "Tipo de negocio", opciones: TIPOS },
    { nombre: "address", titulo: "Dirección", autocomplete: "street-address", required: "", ayuda: "Con la calle, el número y la ciudad te encuentran en el buscador y en el mapa." },
    { nombre: "phone", titulo: "Teléfono", tipo: "tel", autocomplete: "tel", required: "", maxlength: 30, ayuda: "Lo ven tus clientes, para llamarte si lo necesitan." },
    { nombre: "description", titulo: "Descripción", tipo: "textarea", ayuda: "Una o dos frases sobre lo que haces. Hasta 255 letras." }
];

function revisar(nombre, valor) {
    if (nombre === "phone" && valor.replace(/\D/g, "").length < 9) {
        throw new Error("Escribe un teléfono de al menos 9 cifras.");
    }
    if (!valor && nombre !== "description") {
        throw new Error("Este dato no puede quedar vacío.");
    }
}

// alCambiar recibe el negocio ya guardado
export function pintarDatos(negocio, alCambiar) {
    const pintar = () => document.getElementById("lista-datos").replaceChildren(...DATOS.map(({ nombre, titulo, ...campo }) => {
        const valor = negocio[nombre] ?? "";
        return crearFila({
            id: nombre,
            titulo,
            valor: campo.opciones ? campo.opciones[valor] : valor,
            boton: valor ? "Cambiar" : "Añadir",
            campos: [{ nombre, titulo, valor, maxlength: 255, ...campo }],
            enviar: async (valores) => {
                const nuevo = valores[nombre].trim();
                revisar(nombre, nuevo);
                negocio = await cambiarNegocio(negocio.id, { [nombre]: nuevo });
                alCambiar(negocio);
                return "Guardado. Tus clientes ya lo ven.";
            }
        }, (id, mensaje) => {
            pintar();
            marcarHecho(id, mensaje);
        }, "panel");
    }));

    document.getElementById("ver-pagina").href = `reserva.html?negocio=${negocio.id}`;
    pintar();
}
