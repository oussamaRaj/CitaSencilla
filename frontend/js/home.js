// Portada. Los enlaces funcionan sin este archivo: aquí se adaptan. La calle se anima en home.css.
import { leerSesion, recordarTipo } from "./session.js";

// Con la sesión iniciada, los botones van directos a la aplicación
if (leerSesion()) {
    const entrar = document.getElementById("entrar");
    entrar.textContent = "Mis citas";
    entrar.href = "pages/citas.html";

    for (const enlace of document.querySelectorAll("[data-destino]")) {
        enlace.href = `pages/${enlace.dataset.destino}.html`;
    }
}

// El tipo elegido se recuerda para filtrar la lista después de entrar
for (const enlace of document.querySelectorAll("[data-tipo]")) {
    enlace.addEventListener("click", () => recordarTipo(enlace.dataset.tipo));
}

// Cada ejemplo espera quieto y se mueve al llegar a él. Sin este archivo se ven ya terminados
const observador = new IntersectionObserver((entradas) => {
    for (const { isIntersecting, target } of entradas) {
        if (isIntersecting) {
            target.classList.remove("por-ver");
            observador.unobserve(target);
        }
    }
}, { threshold: 0.6 });

for (const escena of document.querySelectorAll(".escena, .agenda")) {
    escena.classList.add("por-ver");
    observador.observe(escena);
}

// El poste del barbero solo gira mientras se ve la calle
const calle = document.querySelector(".calle");
new IntersectionObserver(([{ isIntersecting }]) => calle.classList.toggle("parada", !isIntersecting)).observe(calle);
