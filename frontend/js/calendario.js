// Añade una cita al calendario del móvil o del ordenador con un archivo .ics, que entienden todos los calendarios
import { crearBoton } from "./page.js";

const MINUTOS_AVISO = 60;
const MAX_LINEA = 74;

// Los nombres los escriben otras personas: comas, puntos y coma y saltos tienen un significado en el archivo
const limpiar = (texto) => texto.replace(/[\\;,]/g, "\\$&").replace(/\s*\n\s*/g, "\\n");

// El formato no admite líneas de más de 75 bytes: siguen en la siguiente, que empieza por un espacio
function partir(linea) {
    const partes = [""];
    let bytes = 0;
    for (const letra of linea) {
        const ocupa = new TextEncoder().encode(letra).length;
        if (bytes + ocupa > MAX_LINEA) {
            partes.push(" ");
            bytes = 1;
        }
        partes[partes.length - 1] += letra;
        bytes += ocupa;
    }
    return partes.join("\r\n");
}

// Sin zona horaria: es la hora del local, la misma que se ve en la web
const momento = (dia, hora) => `${dia.replaceAll("-", "")}T${hora.replaceAll(":", "").padEnd(6, "0")}`;

export function crearIcs(cita, ahora = new Date()) {
    const notas = [
        cita.professionalName && `Con ${cita.professionalName}.`,
        cita.status === "PENDING" && "El negocio todavía tiene que confirmarla.",
        cita.businessPhone && `Teléfono: ${cita.businessPhone}.`,
        `Para cambiarla o cancelarla: ${new URL("../pages/citas.html", import.meta.url).href}`
    ].filter(Boolean).join("\n");

    return [
        "BEGIN:VCALENDAR",
        "VERSION:2.0",
        "PRODID:-//CitaSencilla//ES",
        "CALSCALE:GREGORIAN",
        "METHOD:PUBLISH",
        "BEGIN:VEVENT",
        // Siempre el mismo para cada cita: si cambia de hora y se añade otra vez, la sustituye
        `UID:cita-${cita.id}@citasencilla.es`,
        `SEQUENCE:${Math.floor(ahora.getTime() / 1000)}`,
        `DTSTAMP:${ahora.toISOString().replace(/[-:]|\.\d+/g, "")}`,
        `DTSTART:${momento(cita.appointmentDate, cita.startTime)}`,
        `DTEND:${momento(cita.appointmentDate, cita.endTime)}`,
        `SUMMARY:${limpiar(`${cita.offeredServiceName} en ${cita.businessName}`)}`,
        ...(cita.businessAddress ? [`LOCATION:${limpiar(cita.businessAddress)}`] : []),
        `DESCRIPTION:${limpiar(notas)}`,
        "BEGIN:VALARM",
        "ACTION:DISPLAY",
        `DESCRIPTION:${limpiar(`Tu cita en ${cita.businessName}`)}`,
        `TRIGGER:-PT${MINUTOS_AVISO}M`,
        "END:VALARM",
        "END:VEVENT",
        "END:VCALENDAR"
    ].map(partir).join("\r\n") + "\r\n";
}

export function botonCalendario(cita) {
    return crearBoton("Añadir al calendario", "boton boton-claro", () => {
        const direccion = URL.createObjectURL(new Blob([crearIcs(cita)], { type: "text/calendar;charset=utf-8" }));
        const enlace = document.createElement("a");
        enlace.href = direccion;
        enlace.download = `cita-${cita.appointmentDate}.ics`;
        enlace.click();
        // El móvil puede tardar en abrirlo
        setTimeout(() => URL.revokeObjectURL(direccion), 60000);
    });
}
