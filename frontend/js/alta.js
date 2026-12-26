import { obtenerMisNegocios, solicitarNegocio } from "./api.js";
import { conBotonOcupado, mostrarAviso, mostrarErrores } from "./forms.js";
import { crear, exigirSesion, explicarError } from "./page.js";

const ESTADOS = {
    PENDING: "Pendiente de revisión. Todavía no aparece en CitaSencilla.",
    APPROVED: "Publicado en CitaSencilla.",
    REJECTED: "No hemos podido aprobar esta solicitud. Puedes corregirla y enviarla otra vez.",
    SUSPENDED: "Suspendido. Los clientes no pueden verlo ahora."
};

const formulario = document.getElementById("formulario");

async function cargar() {
    const negocios = await obtenerMisNegocios();

    document.getElementById("solicitudes").replaceChildren(...negocios.map((negocio) =>
        crear("div", { clase: `solicitud${negocio.status === "APPROVED" ? "" : " solicitud-pendiente"}` },
            crear("b", { texto: negocio.name }),
            crear("span", { texto: ESTADOS[negocio.status] }),
            ...(negocio.statusReason ? [crear("span", { texto: `Motivo: ${negocio.statusReason}` })] : []),
            ...(negocio.status === "APPROVED" || negocio.status === "SUSPENDED"
                ? [crear("a", { texto: "Abrir su panel", href: `panel.html?negocio=${negocio.id}` })]
                : [])
        )
    ));

    // Solo puede haber una solicitud pendiente a la vez
    formulario.hidden = negocios.some((negocio) => negocio.status === "PENDING");
}

formulario.addEventListener("submit", async (evento) => {
    evento.preventDefault();
    mostrarAviso("");

    const valor = (campo) => formulario.elements[campo].value.trim();
    const negocio = {
        name: valor("nombre"),
        type: valor("tipo"),
        address: valor("direccion"),
        phone: valor("telefono"),
        description: valor("descripcion")
    };

    if (!mostrarErrores({
        nombre: negocio.name ? "" : "Escribe el nombre del negocio.",
        tipo: negocio.type ? "" : "Elige el tipo de negocio.",
        direccion: negocio.address ? "" : "Escribe la dirección.",
        telefono: negocio.phone.replace(/\D/g, "").length >= 9 ? "" : "Escribe un teléfono de al menos 9 cifras."
    })) {
        return;
    }

    await conBotonOcupado("Enviando…", async () => {
        try {
            await solicitarNegocio(negocio);
            formulario.reset();
            await cargar();
            scrollTo(0, 0);
        } catch (error) {
            mostrarAviso(explicarError(error, "alta"));
        }
    });
});

if (exigirSesion("alta")) {
    cargar().catch((error) => {
        formulario.hidden = false;
        mostrarAviso(explicarError(error, "alta"));
    });
}
