import { API_URL } from "./config.js";
import { leerSesion } from "./session.js";

// Error con un mensaje que se puede enseñar a la persona.
// estado es el código HTTP, o 0 si no se pudo conectar. motivo solo viene en algunos errores.
export class ErrorApi extends Error {
    constructor(mensaje, estado, motivo) {
        super(mensaje);
        this.estado = estado;
        this.motivo = motivo;
    }
}

async function pedir(ruta, { metodo = "GET", datos } = {}) {
    const cabeceras = {};
    const sesion = leerSesion();

    if (sesion) {
        cabeceras.Authorization = `Bearer ${sesion.token}`;
    }
    if (datos !== undefined) {
        cabeceras["Content-Type"] = "application/json";
    }

    let respuesta;
    try {
        respuesta = await fetch(API_URL + ruta, {
            method: metodo,
            headers: cabeceras,
            body: datos === undefined ? undefined : JSON.stringify(datos)
        });
    } catch {
        throw new ErrorApi("No se ha podido conectar con CitaSencilla. Comprueba tu conexión y vuelve a intentarlo.", 0);
    }

    const cuerpo = await respuesta.json().catch(() => null);

    if (!respuesta.ok) {
        throw new ErrorApi(cuerpo?.message ?? "Algo ha fallado. Vuelve a intentarlo en unos minutos.", respuesta.status, cuerpo?.reason);
    }
    return cuerpo;
}

// codigos: { correo, movil }. El del correo se pide la primera vez; el del móvil, si está activado
export async function iniciarSesion(email, clave, codigos = {}) {
    const { token } = await pedir("/auth/login", {
        metodo: "POST",
        datos: { email, password: clave, emailCode: codigos.correo, code: codigos.movil }
    });
    return token;
}

export function registrar(nombre, email, clave) {
    return pedir("/users", {
        metodo: "POST",
        datos: { name: nombre, email, password: clave }
    });
}

export const pedirOtroCodigo = (email, clave) =>
    pedir("/auth/verification", { metodo: "POST", datos: { email, password: clave } });

export const pedirCodigoRecuperacion = (email) => pedir("/auth/password/forgot", { metodo: "POST", datos: { email } });
export const recuperarClave = (email, codigo, nueva) =>
    pedir("/auth/password/reset", { metodo: "POST", datos: { email, code: codigo, newPassword: nueva } });

// Mensaje desde Contacto o desde el chat. El nombre y el correo solo hacen falta sin sesión
export const enviarMensaje = ({ mensaje, asunto, nombre, email, pagina, denuncia = false }) =>
    pedir("/support", { metodo: "POST", datos: { message: mensaje, topic: asunto, name: nombre, email, page: pagina, report: denuncia } });

export const obtenerUsuario = (id) => pedir(`/users/${id}`);
export const guardarDatos = (id, nombre, telefono) =>
    pedir(`/users/${id}`, { metodo: "PUT", datos: { name: nombre, phone: telefono } });
// Cambiar el correo también tiene dos pasos. El código llega al correo nuevo
export const pedirCodigoCorreo = (id, clave, nuevo) =>
    pedir(`/users/${id}/email-code`, { metodo: "POST", datos: { currentPassword: clave, newEmail: nuevo } });
export const cambiarCorreo = (id, codigo) => pedir(`/users/${id}/email`, { metodo: "PATCH", datos: { code: codigo } });
export const eliminarCuenta = (id, clave) =>
    pedir(`/users/${id}/deletion`, { metodo: "POST", datos: { currentPassword: clave } });
// Cambiar la contraseña tiene dos pasos: pedir el código al correo y enviarlo con la nueva
export const pedirCodigoClave = (id, actual) =>
    pedir(`/users/${id}/password-code`, { metodo: "POST", datos: { currentPassword: actual } });
export const cambiarClave = (id, actual, nueva, codigo) =>
    pedir(`/users/${id}/password`, { metodo: "PATCH", datos: { currentPassword: actual, newPassword: nueva, code: codigo } });

export const obtenerNegocios = () => pedir("/businesses");
export const obtenerNegocio = (id) => pedir(`/businesses/${id}`);
export const obtenerMisNegocios = () => pedir("/businesses/mine");
export const solicitarNegocio = (negocio) => pedir("/businesses", { metodo: "POST", datos: negocio });

export const obtenerServicios = (negocioId) => pedir(`/offered-services/business/${negocioId}`);
export const obtenerServicio = (id) => pedir(`/offered-services/${id}`);
export const obtenerHorario = (negocioId) => pedir(`/working_hours/business/${negocioId}`);

// Vacaciones y festivos que no han terminado: [{ id, firstDay, lastDay }]
export const obtenerCierres = (negocioId) => pedir(`/closed-periods/business/${negocioId}`);

export const obtenerProfesionales = (negocioId) => pedir(`/professionals/business/${negocioId}`);

// Sin profesionalId, valen las horas en las que haya alguien libre
// moviendoId: la cita que se va a cambiar. Su propio hueco cuenta como libre
export function obtenerHorasLibres(negocioId, servicioId, fecha, profesionalId, moviendoId) {
    const filtros = new URLSearchParams({ businessId: negocioId, serviceId: servicioId, date: fecha });
    if (profesionalId) {
        filtros.set("professionalId", profesionalId);
    }
    if (moviendoId) {
        filtros.set("movingId", moviendoId);
    }
    return pedir(`/appointments/available?${filtros}`);
}

export function crearCita(negocioId, servicioId, fecha, hora, profesionalId) {
    return pedir("/appointments", {
        metodo: "POST",
        datos: {
            appointmentDate: fecha,
            startTime: hora,
            business: { id: negocioId },
            offeredService: { id: servicioId },
            professional: profesionalId ? { id: profesionalId } : null
        }
    });
}

// El negocio apunta la cita de alguien sin cuenta
export const apuntarCita = (negocioId, datos) => pedir(`/appointments/business/${negocioId}`, { metodo: "POST", datos });

export function cambiarCita(id, fecha, hora) {
    return pedir(`/appointments/${id}`, {
        metodo: "PATCH",
        datos: { appointmentDate: fecha, startTime: hora }
    });
}

export const obtenerCita = (id) => pedir(`/appointments/${id}`);
export const obtenerCitasDe = (clienteId) => pedir(`/appointments/client/${clienteId}`);
export const cancelarCita = (id) => pedir(`/appointments/${id}/cancel`, { metodo: "PATCH" });

// Para el administrador. accion: "approve", "reject" o "suspend". Las dos últimas piden un motivo
export const obtenerNegociosAdmin = () => pedir("/admin/businesses");
export const revisarNegocio = (id, accion, motivo) =>
    pedir(`/admin/businesses/${id}/${accion}`, { metodo: "PATCH", ...(motivo ? { datos: { reason: motivo } } : {}) });

export const obtenerResumen = () => pedir("/admin/summary");
export const obtenerMensajes = (resueltos) => pedir(`/admin/messages?resolved=${resueltos}`);
export const resolverMensaje = (id, resuelto) =>
    pedir(`/admin/messages/${id}/resolved`, { metodo: "PATCH", datos: { resolved: resuelto } });
export const responderMensaje = (id, texto) =>
    pedir(`/admin/messages/${id}/reply`, { metodo: "POST", datos: { text: texto } });
export const obtenerAcciones = () => pedir("/admin/actions");
export const obtenerCitasDelDia = (fecha) => pedir(`/appointments/date/${fecha}`);
export const cambiarNegocio = (id, datos) => pedir(`/businesses/${id}`, { metodo: "PATCH", datos });
export const cambiarDueno = (id, email) => pedir(`/admin/businesses/${id}/owner`, { metodo: "PATCH", datos: { email } });
export const darTiempoGratis = (id, fecha) => pedir(`/admin/businesses/${id}/free-until`, { metodo: "PATCH", datos: { date: fecha } });

export const buscarUsuarios = (texto) => pedir(`/admin/users?${new URLSearchParams({ search: texto })}`);
export const obtenerFichaUsuario = (id) => pedir(`/admin/users/${id}`);
export const cambiarDatosDe = (id, nombre, telefono) =>
    pedir(`/admin/users/${id}`, { metodo: "PUT", datos: { name: nombre, phone: telefono } });
export const cambiarCorreoDe = (id, email) => pedir(`/admin/users/${id}/email`, { metodo: "PATCH", datos: { email } });
export const confirmarCorreoDe = (id) => pedir(`/admin/users/${id}/verify-email`, { metodo: "POST" });
export const enviarCodigoClaveA = (id) => pedir(`/admin/users/${id}/password-reset`, { metodo: "POST" });
export const bloquearUsuario = (id, bloqueado, motivo) =>
    pedir(`/admin/users/${id}/blocked`, { metodo: "PATCH", datos: { blocked: bloqueado, reason: motivo } });
export const eliminarUsuario = (id) => pedir(`/admin/users/${id}/erase`, { metodo: "POST" });

// Código de verificación del móvil del administrador
export const obtenerVerificacion = () => pedir("/admin/two-factor");
export const crearClaveMovil = (clave) => pedir("/admin/two-factor/setup", { metodo: "POST", datos: { password: clave } });
export const activarVerificacion = (codigo) => pedir("/admin/two-factor/enable", { metodo: "POST", datos: { code: codigo } });
export const quitarVerificacion = (clave, codigo) =>
    pedir("/admin/two-factor/disable", { metodo: "POST", datos: { password: clave, code: codigo } });

// Para el dueño del negocio
// Las dos primeras devuelven { url }: la página de Stripe a la que hay que ir
export const activarSuscripcion = (negocioId) => pedir(`/businesses/${negocioId}/subscription/checkout`, { metodo: "POST" });
export const gestionarSuscripcion = (negocioId) => pedir(`/businesses/${negocioId}/subscription/portal`, { metodo: "POST" });
export const actualizarSuscripcion = (negocioId) => pedir(`/businesses/${negocioId}/subscription/refresh`, { metodo: "POST" });
export const obtenerSuscripcion = (negocioId) => pedir(`/businesses/${negocioId}/subscription`);
export const obtenerCitasDelNegocio = (negocioId) => pedir(`/appointments/business/${negocioId}`);
export const confirmarCita = (id) => pedir(`/appointments/${id}/confirm`, { metodo: "PATCH" });
export const completarCita = (id) => pedir(`/appointments/${id}/complete`, { metodo: "PATCH" });
export const marcarNoVino = (id) => pedir(`/appointments/${id}/no-show`, { metodo: "PATCH" });

export const crearServicio = (negocioId, servicio) =>
    pedir("/offered-services", { metodo: "POST", datos: { ...servicio, business: { id: negocioId } } });
export const cambiarServicio = (id, servicio) => pedir(`/offered-services/${id}`, { metodo: "PATCH", datos: servicio });
export const eliminarServicio = (id) => pedir(`/offered-services/${id}`, { metodo: "DELETE" });

// tramos: [{ dayOfWeek, openTime, closeTime }]. Los días que no están quedan cerrados
export const guardarSemana = (negocioId, tramos) =>
    pedir(`/working_hours/business/${negocioId}`, { metodo: "PUT", datos: tramos });

export const crearCierre = (negocioId, desde, hasta) =>
    pedir(`/closed-periods/business/${negocioId}`, { metodo: "POST", datos: { firstDay: desde, lastDay: hasta } });
export const quitarCierre = (id) => pedir(`/closed-periods/${id}`, { metodo: "DELETE" });

export const crearProfesional = (negocioId, nombre) =>
    pedir("/professionals", { metodo: "POST", datos: { businessId: negocioId, name: nombre } });
export const cambiarProfesional = (id, nombre) => pedir(`/professionals/${id}`, { metodo: "PATCH", datos: { name: nombre } });
export const quitarProfesional = (id) => pedir(`/professionals/${id}`, { metodo: "DELETE" });
