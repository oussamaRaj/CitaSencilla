// Botón de ayuda, en todas las páginas. El chat se descarga solo si se va a usar
import { crearBoton } from "./page.js";

const cargar = () => import("./chat-ventana.js");

const abrir = crearBoton("Ayuda", "chat-abrir", async () => {
    try {
        (await cargar()).alternar();
    } catch {
        // Sin conexión no se puede cargar: queda la página de Contacto
        location.assign(new URL("../pages/contacto.html", import.meta.url));
    }
});
abrir.setAttribute("aria-expanded", "false");
abrir.setAttribute("aria-controls", "chat");
// Al acercarse al botón se va descargando, para que abra al momento
for (const gesto of ["pointerenter", "focus"]) {
    abrir.addEventListener(gesto, () => cargar().catch(() => {}), { once: true });
}

document.body.append(abrir);
