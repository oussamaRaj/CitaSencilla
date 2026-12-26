package com.citafacil;

import com.citafacil.billing.StripeGateway;
import com.citafacil.entity.business.Business;
import com.citafacil.entity.business.BusinessStatus;
import com.citafacil.entity.business.BusinessType;
import com.citafacil.entity.offered_service.OfferedService;
import com.citafacil.entity.professional.Professional;
import com.citafacil.entity.user.Role;
import com.citafacil.entity.user.User;
import com.citafacil.entity.working_hours.WorkingHours;
import com.citafacil.repository.*;
import com.citafacil.security.JwtService;
import com.citafacil.service.EmailService;
import com.jayway.jsonpath.JsonPath;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

/**
 * Base de las pruebas: arranca la aplicación entera contra un PostgreSQL temporal
 * que se crea y se borra solo. Nunca usa la base de datos de CitaSencilla ni envía correos.
 */
@TestPropertySource(properties = "app.payments=true")
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTest {

    protected static final String PASSWORD = "clave-de-prueba";

    private static final EmbeddedPostgres DATABASE = startDatabase();
    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired protected MockMvc mvc;
    @Autowired protected UserRepository users;
    @Autowired protected BusinessRepository businesses;
    @Autowired protected OfferedServiceRepository services;
    @Autowired protected WorkingHoursRepository workingHours;
    @Autowired protected ProfessionalRepository professionals;
    @Autowired protected AppointmentRepository appointments;
    @Autowired protected PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    @MockitoBean protected EmailService emailService;
    @MockitoBean protected StripeGateway stripe;

    private static EmbeddedPostgres startDatabase() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> DATABASE.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("jwt.secret", () -> Base64.getEncoder().encodeToString(new byte[32]));
        registry.add("stripe.sync.initial-delay", () -> "PT24H");
        registry.add("app.reminders.initial-delay", () -> "PT24H");
        registry.add("spring.jpa.show-sql", () -> "false");
    }

    // ---------- Peticiones ----------

    /** Llama a la API como ese usuario, o sin sesión si es null. */
    protected ResultActions call(HttpMethod method, String path, User user, String json) throws Exception {
        return call(method, path, user, json, "10.0.0.1");
    }

    protected ResultActions call(HttpMethod method, String path, User user, String json, String address)
            throws Exception {
        MockHttpServletRequestBuilder builder = request(method, path).with(request -> {
            request.setRemoteAddr(address);
            return request;
        });
        if (user != null) {
            builder.header("Authorization", bearer(user));
        }
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return mvc.perform(builder);
    }

    protected String bearer(User user) {
        return "Bearer " + jwtService.generateToken(user.getId(), user.getEmail(), user.getRole().name());
    }

    protected ResultActions get(String path, User user) throws Exception {
        return call(HttpMethod.GET, path, user, null);
    }

    protected ResultActions post(String path, User user, String json) throws Exception {
        return call(HttpMethod.POST, path, user, json);
    }

    protected ResultActions put(String path, User user, String json) throws Exception {
        return call(HttpMethod.PUT, path, user, json);
    }

    protected ResultActions patch(String path, User user, String json) throws Exception {
        return call(HttpMethod.PATCH, path, user, json);
    }

    protected ResultActions delete(String path, User user) throws Exception {
        return call(HttpMethod.DELETE, path, user, null);
    }

    protected ResultActions book(User client, Shop shop, LocalDate date, String time) throws Exception {
        return book(client, shop, date, time, null);
    }

    protected ResultActions book(User client, Shop shop, LocalDate date, String time, Professional professional)
            throws Exception {
        return post("/api/appointments", client, """
                {"appointmentDate": "%s", "startTime": "%s",
                 "business": {"id": %d}, "offeredService": {"id": %d}, "professional": %s}
                """.formatted(date, time, shop.id(), shop.service().getId(),
                professional == null ? "null" : "{\"id\": %d}".formatted(professional.getId())));
    }

    protected long idOf(ResultActions result) throws Exception {
        Number id = JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
        return id.longValue();
    }

    // ---------- Datos ----------

    /** Un negocio aprobado con un servicio de 60 minutos y horario de lunes de 9 a 14 y de 16 a 20. */
    protected record Shop(User owner, Business business, OfferedService service) {
        public Long id() {
            return business.getId();
        }
    }

    protected String newEmail() {
        return "prueba" + COUNTER.incrementAndGet() + "@prueba.test";
    }

    protected User newUser(Role role) {
        return users.save(new User("Persona de prueba", newEmail(), passwordEncoder.encode(PASSWORD), role));
    }

    protected Shop newShop() {
        return newShop(BusinessStatus.APPROVED);
    }

    protected Shop newShop(BusinessStatus status) {
        User owner = newUser(Role.BUSINESS_OWNER);

        Business business = new Business("Negocio de prueba", null, null, null, owner);
        business.setType(BusinessType.OTHER);
        business.setStatus(status);
        if (status != BusinessStatus.PENDING) {
            business.setTrialEndsOn(LocalDate.now().plusMonths(1));
        }
        business = businesses.save(business);

        OfferedService service = services.save(
                new OfferedService("Servicio", null, 60, new BigDecimal("20.00"), business));
        workingHours.save(new WorkingHours(DayOfWeek.MONDAY, LocalTime.of(9, 0), LocalTime.of(14, 0), business));
        workingHours.save(new WorkingHours(DayOfWeek.MONDAY, LocalTime.of(16, 0), LocalTime.of(20, 0), business));

        return new Shop(owner, business, service);
    }

    protected Professional newProfessional(Shop shop, String name) {
        return professionals.save(new Professional(name, shop.business()));
    }

    protected LocalDate nextMonday() {
        return LocalDate.now().with(TemporalAdjusters.next(DayOfWeek.MONDAY));
    }
}
