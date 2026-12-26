// Dirección del backend. Normalmente es el mismo servidor que muestra la web.
// Solo cambia si se abre con el botón de IntelliJ o con Live Server.
const PUERTOS_DE_EDITOR = ["63342", "5500"];

export const API_URL = PUERTOS_DE_EDITOR.includes(location.port) ? "http://localhost:8080/api" : "/api";
