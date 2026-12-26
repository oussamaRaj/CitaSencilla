// Guarda el token de la sesión. Se borra al cerrar la pestaña.
const CLAVE = "citafacil.token";
export const CHAT = "citafacil.chat";

export function guardarSesion(token) {
    sessionStorage.setItem(CLAVE, token);
}

export function cerrarSesion() {
    sessionStorage.removeItem(CLAVE);
    // La conversación del chat puede llevar sus citas
    sessionStorage.removeItem(CHAT);
}

// Devuelve { token, id, rol } o null si no hay sesión o ha caducado
export function leerSesion() {
    const token = sessionStorage.getItem(CLAVE);
    if (!token) {
        return null;
    }

    try {
        const base64 = token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/");
        const datos = JSON.parse(atob(base64));

        if (datos.exp * 1000 > Date.now()) {
            return { token, id: datos.sub, rol: datos.role };
        }
    } catch {
        // El token está dañado: se trata como si no hubiera sesión
    }

    cerrarSesion();
    return null;
}


// Tipo de negocio elegido en la portada. Se usa una sola vez
const TIPO = "citafacil.tipo";

export const recordarTipo = (tipo) => sessionStorage.setItem(TIPO, tipo);

export function recuperarTipo() {
    const tipo = sessionStorage.getItem(TIPO);
    sessionStorage.removeItem(TIPO);
    return tipo;
}
