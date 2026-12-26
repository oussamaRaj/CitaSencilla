// Panel del dueño: vacaciones y festivos. Esos días nadie puede reservar
import { crearCierre, obtenerCierres, quitarCierre } from "./api.js";
import { aTexto, diaConAno } from "./dates.js";
import { mostrarErrores } from "./forms.js";
import { crear, crearBoton } from "./page.js";

const porId = (id) => document.getElementById(id);
const formulario = porId("formulario-cierre");
const { desde, hasta } = formulario.elements;

let negocioId;
let cierres = [];

const describir = ({ firstDay, lastDay }) =>
    firstDay === lastDay ? diaConAno(firstDay) : `Del ${diaConAno(firstDay)} al ${diaConAno(lastDay)}`;

// Los días están en texto ("2027-01-12"), así que se comparan tal cual
export const estaCerrado = (dia) => cierres.some(({ firstDay, lastDay }) => dia >= firstDay && dia <= lastDay);

function pintar(alQuitar) {
    porId("lista-cierres").replaceChildren(...cierres.map((cierre) => {
        const quitar = crearBoton("Quitar", "boton-texto boton-peligro", () => alQuitar(cierre));
        quitar.setAttribute("aria-label", `Quitar el cierre: ${describir(cierre)}`);
        return crear("li", { clase: "cita" }, crear("b", { clase: "cita-datos", texto: describir(cierre) }), quitar);
    }));
    porId("sin-cierres").hidden = cierres.length > 0;
}

/** intentar(accion): la ejecuta y, si falla, enseña el motivo. alCerrar(cierre, texto): ya está guardado. */
export async function cargarCierres(id, intentar, alCerrar) {
    negocioId = id;
    const hoy = aTexto(new Date());
    desde.min = hoy;
    hasta.min = hoy;

    const refrescar = async () => {
        cierres = await obtenerCierres(negocioId);
        pintar((cierre) => intentar(async () => {
            await quitarCierre(cierre.id);
            await refrescar();
            alCerrar(null);
        }));
    };
    formulario.onsubmit = async (evento) => {
        evento.preventDefault();
        if (!mostrarErrores({
            "cierre-desde": !desde.value ? "Elige el primer día que cierras." : desde.value < hoy ? "Elige un día a partir de hoy." : "",
            "cierre-hasta": hasta.value && hasta.value < desde.value ? "No puede ser anterior al primer día." : ""
        })) {
            return;
        }
        const boton = formulario.querySelector("button");
        boton.disabled = true;
        await intentar(async () => {
            const cierre = await crearCierre(negocioId, desde.value, hasta.value || desde.value);
            formulario.reset();
            await refrescar();
            await alCerrar(cierre, describir(cierre));
        });
        boton.disabled = false;
    };
    // Lo normal es cerrar desde ese día en adelante: el calendario del último día empieza ahí
    desde.onchange = () => {
        hasta.min = desde.value || hoy;
    };
    await refrescar();
}
