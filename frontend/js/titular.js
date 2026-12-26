// Datos del titular de la web. La ley obliga a mostrarlos: rellénalos antes de publicar.
// Son públicos: cualquiera que abra el aviso legal los verá.
const TITULAR = {
    nombre: "",     // Nombre y apellidos, o nombre de la empresa
    nif: "",        // NIF, NIE o CIF
    domicilio: ""   // Calle, número, código postal y ciudad
};

for (const hueco of document.querySelectorAll("[data-titular]")) {
    const valor = TITULAR[hueco.dataset.titular];
    hueco.textContent = valor || "Pendiente de completar";
    hueco.classList.toggle("pendiente", !valor);
}
