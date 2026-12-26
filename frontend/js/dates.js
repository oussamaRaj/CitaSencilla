// Fechas en el formato de la API ("2027-01-12") sin pasar por UTC, que cambiaría el día
export function aTexto(fecha) {
    const dos = (numero) => String(numero).padStart(2, "0");
    return `${fecha.getFullYear()}-${dos(fecha.getMonth() + 1)}-${dos(fecha.getDate())}`;
}

export function aFecha(dia, hora = "00:00:00") {
    const [ano, mes, numero] = dia.split("-").map(Number);
    const [horas, minutos] = hora.split(":").map(Number);
    return new Date(ano, mes - 1, numero, horas, minutos);
}

// "09:30:00" -> "9:30"
export const horaCorta = (hora) => hora.slice(0, 5).replace(/^0/, "");

// "Martes 12 de enero"
export function diaLargo(dia) {
    const texto = new Intl.DateTimeFormat("es-ES", { weekday: "long", day: "numeric", month: "long" })
        .format(aFecha(dia))
        .replace(",", "");
    return texto[0].toUpperCase() + texto.slice(1);
}

// "12 de enero de 2027"
export const diaConAno = (dia) =>
    new Intl.DateTimeFormat("es-ES", { day: "numeric", month: "long", year: "numeric" }).format(aFecha(dia));

export const diaSemanaCorto = (fecha) =>
    new Intl.DateTimeFormat("es-ES", { weekday: "short" }).format(fecha).replace(".", "");

// El nombre que usa la API: MONDAY, TUESDAY...
export const diaSemanaApi = (fecha) =>
    new Intl.DateTimeFormat("en-US", { weekday: "long" }).format(fecha).toUpperCase();
