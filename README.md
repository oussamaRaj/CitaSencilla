# CitaSencilla

Web para pedir cita online en peluquerías, barberías, centros de estética y negocios parecidos. El cliente ve las horas libres y reserva sin llamar; el negocio lo tiene todo en su agenda.

![Portada de CitaSencilla](capturas/portada.png)

**Web:** [citasencilla.es](https://citasencilla.es), abierta desde el 28 de diciembre de 2026. Novedades en [Instagram](https://www.instagram.com/citasencilla.es/).

## Qué hace

**Clientes**

- Buscan un negocio por nombre, ciudad o tipo.
- Eligen servicio, profesional, día y una hora que esté libre.
- Cambian o cancelan su cita y reciben los avisos por correo, con un recordatorio el día antes.

**Negocios**

- Agenda del día: confirmar, cambiar, cancelar o marcar que alguien no vino.
- Apuntan las citas de quien llama por teléfono.
- Gestionan servicios, precios, equipo, horario, vacaciones y festivos.
- Historial de cada cliente.

**Administración**

- Aprobar, rechazar o suspender negocios, atender mensajes y ver el registro de acciones.

![La agenda del negocio](capturas/panel.png)

![Buscar, reservar y la agenda, en el móvil](capturas/movil.png)

*Capturas con datos inventados.*

## Tecnologías

| Parte | Con qué |
|---|---|
| Backend | Java 21, Spring Boot 4, Spring Security, Spring Data JPA |
| Base de datos | PostgreSQL 16, con migraciones de Flyway |
| Frontend | HTML, CSS y JavaScript, sin framework |
| Pagos (apagados) | Stripe |
| Servidor | Linux (Ubuntu), Docker y Caddy, con HTTPS y copia de seguridad diaria |

## Lo más interesante del código

- **Dos personas no pueden coger la misma hora.** Se comprueba en el servicio y además lo impide una restricción en PostgreSQL, por si llegan a la vez.
- **Cada negocio solo ve lo suyo.** Los permisos se comprueban en el servidor en cada petición, no solo en la pantalla.
- **Cuentas protegidas:** contraseñas cifradas con BCrypt, verificación por correo, límite de intentos, cierre de sesiones al cambiar la contraseña y código del móvil para el administrador.
- **167 pruebas automáticas** contra un PostgreSQL temporal de verdad: permisos, reservas simultáneas, avisos y reglas de negocio.

## Carpetas

- `backend_CitaFacil`: la API. Las migraciones están en `src/main/resources/db/migration`
- `frontend`: la web, que sirve el propio backend

*CitaFácil fue el primer nombre del proyecto y sigue en algunas carpetas y paquetes.*

## Ponerla en marcha

1. Crea en PostgreSQL una base de datos llamada `citafacil`.
2. Define estas variables de entorno:

   | Variable | Qué es |
   |---|---|
   | `DB_PORT` | Puerto de PostgreSQL, normalmente 5432 |
   | `DB_USER` y `DB_PASSWORD` | Usuario y contraseña de la base de datos |
   | `CITAFACIL_JWT_SECRET` | Clave de las sesiones: al menos 32 bytes aleatorios en Base64 |
   | `MAIL_USERNAME` y `MAIL_PASSWORD` | Opcionales. Sin ellas, los códigos del correo salen en la consola |

3. Arranca la aplicación:

   ```
   cd backend_CitaFacil
   mvn spring-boot:run
   ```

4. Abre http://localhost:8080

Para pasar las pruebas: `mvn test`. No tocan tu base de datos ni envían correos.

## Autor

**Oussama Rajil**, estudiante de 2.º de Desarrollo de Aplicaciones Multiplataforma en Murcia. Busco prácticas o mi primer trabajo como desarrollador.

[GitHub](https://github.com/oussamaRaj) · [LinkedIn](https://www.linkedin.com/in/oussama-rajil-a0606b440)

## Licencia

Todos los derechos reservados. Puedes leer el código para conocer el proyecto, pero no copiarlo ni usarlo sin permiso.
