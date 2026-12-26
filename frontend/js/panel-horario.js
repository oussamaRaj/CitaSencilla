// Panel del dueño: horario de la semana. Cada día ocupa una línea y se abre para cambiarlo
import { guardarSemana, obtenerHorario } from "./api.js";
import { aFecha, diaSemanaApi, horaCorta } from "./dates.js";
import { mostrarAviso } from "./forms.js";
import { crear, crearBoton } from "./page.js";
import { leerSesion } from "./session.js";

const DIAS = {
    MONDAY: "Lunes",
    TUESDAY: "Martes",
    WEDNESDAY: "Miércoles",
    THURSDAY: "Jueves",
    FRIDAY: "Viernes",
    SATURDAY: "Sábado",
    SUNDAY: "Domingo"
};
const CLAVES = Object.keys(DIAS);
const ENTRE_SEMANA = CLAVES.slice(0, 5);

const porId = (id) => document.getElementById(id);
const enTexto = (clave) => DIAS[clave].toLowerCase();
const enumerar = new Intl.ListFormat("es", { type: "conjunction" });
const copiar = (tramos) => tramos.map((tramo) => ({ ...tramo }));

let negocioId;
let guardada = "";
let semana = {};        // { MONDAY: { abierto, tramos: [{ abre, cierra }] } }
let avisado = false;    // ya sabe que tiene cambios sin guardar
let filas = {};         // { MONDAY: { pintar, abrir, cerrar } }

/* Comprobaciones */

function errorDe(clave) {
    const { abierto, tramos } = semana[clave];
    let anterior = "";
    for (const { abre, cierra } of abierto ? tramos : []) {
        if (!abre || !cierra) {
            return "Falta alguna hora.";
        }
        if (abre >= cierra) {
            return "La hora de cierre debe ser posterior a la de apertura.";
        }
        if (abre < anterior) {
            return "La tarde debe empezar después de cerrar por la mañana.";
        }
        anterior = cierra;
    }
    return "";
}

const comoTexto = () => JSON.stringify(CLAVES.map((clave) => semana[clave].abierto && semana[clave].tramos));
const hayCambios = () => Boolean(guardada) && comoTexto() !== guardada;

function avisarCambios(mensaje = "Tienes cambios sin guardar.") {
    porId("barra-horario").hidden = !hayCambios();
    porId("cambios-horario").textContent = hayCambios() ? mensaje : "";
}

/* Un día */

function resumir(clave) {
    const { abierto, tramos } = semana[clave];
    if (!abierto) {
        return ["Cerrado"];
    }
    if (errorDe(clave)) {
        return ["Revisa las horas"];
    }
    // Cada tramo entero: si no cabe, pasa a la línea siguiente sin partirse
    return tramos.flatMap(({ abre, cierra }, i) =>
        [i ? " " : "", crear("span", { texto: `${i ? "y " : ""}${horaCorta(abre)} a ${horaCorta(cierra)}` })]);
}

function crearHora(tramo, parte, etiqueta, descripcion, alCambiar) {
    const campo = crear("input", { type: "time", value: tramo[parte], "aria-label": descripcion });
    campo.addEventListener("input", () => {
        tramo[parte] = campo.value;
        alCambiar();
    });
    return crear("label", {}, etiqueta, campo);
}

// Elige a qué días se copian las horas de este. Empiezan marcados los que ya abren
function crearCopia(clave, alTerminar) {
    const otros = CLAVES.filter((otra) => otra !== clave);
    const abiertos = otros.filter((otra) => semana[otra].abierto);
    const elegidos = new Set(abiertos.length ? abiertos : otros.filter((otra) => ENTRE_SEMANA.includes(otra)));

    const hacerCopia = crearBoton("Copiar", "boton boton-claro", () => {
        for (const otra of elegidos) {
            semana[otra] = { abierto: true, tramos: copiar(semana[clave].tramos) };
            filas[otra].pintar();
        }
        alTerminar(enumerar.format(otros.filter((otra) => elegidos.has(otra)).map(enTexto)));
    });
    const dias = otros.map((otra) => {
        const boton = crearBoton(DIAS[otra], "opcion", () => {
            elegidos[elegidos.has(otra) ? "delete" : "add"](otra);
            boton.setAttribute("aria-pressed", String(elegidos.has(otra)));
            hacerCopia.disabled = !elegidos.size;
        });
        boton.setAttribute("aria-pressed", String(elegidos.has(otra)));
        return boton;
    });
    return crear("div", { clase: "horario-copia" },
        crear("p", { texto: `Poner las horas del ${enTexto(clave)} también en:` }),
        crear("div", { clase: "opciones", role: "group", "aria-label": "Días" }, ...dias),
        hacerCopia);
}

function crearDia(clave) {
    const nombre = DIAS[clave];
    const casilla = crear("input", { type: "checkbox", id: `abre-${clave}` });
    const resumen = crear("span", { clase: "horario-resumen" });
    const editor = crear("div", { clase: "horario-editor" });
    const cambiar = crearBoton("Cambiar", "boton-texto", () => abrir());
    cambiar.setAttribute("aria-label", `Cambiar las horas del ${enTexto(clave)}`);

    function pintar() {
        const { abierto } = semana[clave];
        casilla.checked = abierto;
        resumen.replaceChildren(...resumir(clave));
        resumen.classList.toggle("error", Boolean(errorDe(clave)));
        cambiar.hidden = !abierto || !editor.hidden;
        cambiar.setAttribute("aria-expanded", String(!editor.hidden));
    }

    function cerrar() {
        editor.hidden = true;
        editor.replaceChildren();
        pintar();
    }

    function abrir() {
        for (const otra of CLAVES) {
            filas[otra].cerrar();
        }
        editor.hidden = false;
        pintarEditor();
        pintar();
        editor.querySelector("input").focus();
    }

    function pintarEditor() {
        const { tramos } = semana[clave];
        const partido = tramos.length > 1;
        const error = crear("p", { clase: "error", role: "alert" });
        const alCambiar = () => {
            error.textContent = "";
            pintar();
            avisarCambios();
        };

        const descanso = crearBoton(partido ? "Quitar descanso" : "Añadir descanso", "boton-texto", () => {
            if (partido) {
                // Al quitar el descanso, el día sigue abierto hasta la hora de cierre de la tarde
                semana[clave].tramos = [{ abre: tramos[0].abre, cierra: tramos.at(-1).cierra }];
            } else {
                const [{ abre, cierra }] = tramos;
                semana[clave].tramos = [{ abre, cierra: "14:00" }, { abre: "16:00", cierra: cierra > "16:00" ? cierra : "20:00" }];
            }
            pintarEditor();
            alCambiar();
            editor.querySelector("[data-descanso]").focus();
        });
        descanso.dataset.descanso = "";

        const copia = crearBoton("Copiar a otros días", "boton-texto", () => {
            error.textContent = errorDe(clave);
            if (!error.textContent) {
                const panel = crearCopia(clave, (dias) => {
                    cerrar();
                    cambiar.focus();
                    avisarCambios(`Copiado a ${dias}. Falta guardar.`);
                });
                copia.hidden = true;
                editor.append(panel);
                panel.querySelector("button").focus();
            }
        });

        editor.replaceChildren(
            ...tramos.map((tramo, i) => {
                const parte = partido ? (i ? ", tarde" : ", mañana") : "";
                return crear("div", { clase: "tramo" },
                    crearHora(tramo, "abre", "De", `${nombre}${parte}, abre a las`, alCambiar),
                    crearHora(tramo, "cierra", "a", `${nombre}${parte}, cierra a las`, alCambiar));
            }),
            error,
            crear("div", { clase: "horario-acciones" },
                crearBoton("Listo", "boton boton-claro", () => {
                    error.textContent = errorDe(clave);
                    if (!error.textContent) {
                        cerrar();
                        cambiar.focus();
                    }
                }),
                descanso, copia));
    }

    casilla.addEventListener("change", () => {
        const dia = semana[clave];
        dia.abierto = casilla.checked;
        if (!dia.abierto) {
            cerrar();
        } else if (!dia.tramos.length) {
            // Lo normal es abrir igual que el día anterior
            const parecido = CLAVES.slice(0, CLAVES.indexOf(clave)).reverse().find((otra) => semana[otra].abierto && !errorDe(otra));
            dia.tramos = parecido ? copiar(semana[parecido].tramos) : [{ abre: "09:00", cierra: "20:00" }];
            if (!parecido) {
                abrir();
            }
        }
        pintar();
        avisarCambios();
    });

    editor.hidden = true;
    filas[clave] = {
        pintar, cerrar, abrir,
        mostrarError: (mensaje) => {
            editor.querySelector(".error").textContent = mensaje;
        }
    };
    pintar();
    return crear("div", { clase: "horario-dia", "data-dia": clave },
        casilla, crear("label", { for: casilla.id, texto: nombre }), resumen, cambiar, editor);
}

/* La semana */

export async function cargarHorario(id) {
    negocioId = id;
    const horario = (await obtenerHorario(id)).sort((a, b) => a.openTime.localeCompare(b.openTime));

    semana = Object.fromEntries(CLAVES.map((clave) => {
        const tramos = horario.filter((tramo) => tramo.dayOfWeek === clave)
            .map(({ openTime, closeTime }) => ({ abre: openTime.slice(0, 5), cierra: closeTime.slice(0, 5) }));
        return [clave, { abierto: tramos.length > 0, tramos }];
    }));
    guardada = comoTexto();
    avisado = false;
    filas = {};
    porId("lista-horario").replaceChildren(...CLAVES.map(crearDia));
    avisarCambios();
}

// ¿Cabe esta cita en el horario guardado?
export function cabeEnHorario(cita) {
    const { abierto, tramos } = semana[diaSemanaApi(aFecha(cita.appointmentDate))];
    return abierto && tramos.some(({ abre, cierra }) =>
        cita.startTime.slice(0, 5) >= abre && cita.endTime.slice(0, 5) <= cierra);
}

// Devuelve false, y enseña dónde, si alguna hora no es válida
export function revisarHorario() {
    const mal = CLAVES.find(errorDe);
    if (mal) {
        filas[mal].abrir();
        filas[mal].mostrarError(errorDe(mal));
    }
    return !mal;
}

export async function guardarHorario() {
    await guardarSemana(negocioId, CLAVES.flatMap((clave) => !semana[clave].abierto ? [] :
        semana[clave].tramos.map(({ abre, cierra }) => ({ dayOfWeek: clave, openTime: abre, closeTime: cierra }))));
    await cargarHorario(negocioId);
}

// Sin sesión ya no se puede guardar nada: no se pregunta
addEventListener("beforeunload", (evento) => {
    if (hayCambios() && leerSesion()) {
        evento.preventDefault();
    }
});

// Al cerrar la sesión con cambios se avisa una vez. Si lo vuelve a pulsar, sale sin guardar
addEventListener("salir", (evento) => {
    if (hayCambios() && !avisado) {
        avisado = true;
        evento.preventDefault();
        mostrarAviso("Has cambiado el horario y no lo has guardado. Guárdalo, o pulsa «Cerrar sesión» otra vez para salir sin guardar.");
        porId("aviso").scrollIntoView({ block: "center" });
    }
});
