package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.config.JiraProperties;
import com.djuancito.reposteria.entidad.Contacto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestClient;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withBadRequest;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withNoContent;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class JiraServiceTest {

    private JiraProperties properties;
    private MockRestServiceServer server;
    private JiraService jiraService;

    @BeforeEach
    void setUp() {
        properties = new JiraProperties();
        properties.setBaseUrl("https://djuancito.atlassian.net/");
        properties.setEmail("agente@djuancito.com");
        properties.setApiToken("secreto-super-privado");
        properties.setServiceDeskId("1");
        properties.setSupportRequestTypeId("1");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        jiraService = new JiraService(properties, builder.build());
    }

    @Test
    void crearTicketSoporte_enviaRequestYAsignaEtiquetaContacto() {
        Contacto contacto = crearContactoEjemplo(42);

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/servicedeskapi/request"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", containsString("Basic ")))
                .andExpect(jsonPath("$.serviceDeskId").value("1"))
                .andExpect(jsonPath("$.requestTypeId").value("1"))
                .andExpect(jsonPath("$.raiseOnBehalfOf").value("cliente@correo.com"))
                .andExpect(jsonPath("$.requestFieldValues.summary").value("[CONTACTO-42] Soporte - María López"))
                .andRespond(withSuccess("{\"issueKey\":\"SOP-101\",\"issueId\":\"10001\"}", MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/api/3/issue/SOP-101"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.update.labels[0].add").value("contacto-42"))
                .andRespond(withNoContent());

        Optional<String> issueKey = jiraService.crearTicketSoporte(contacto);

        assertEquals(Optional.of("SOP-101"), issueKey);
        server.verify();
    }

    @Test
    void crearTicketSoporte_reintentaSinRaiseOnBehalfOfSoloSiHay400() {
        Contacto contacto = crearContactoEjemplo(77);

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/servicedeskapi/request"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.raiseOnBehalfOf").value("cliente@correo.com"))
                .andRespond(withBadRequest());

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/servicedeskapi/request"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(content().string(not(containsString("raiseOnBehalfOf"))))
                .andRespond(withSuccess("{\"issueKey\":\"SOP-102\"}", MediaType.APPLICATION_JSON));

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/api/3/issue/SOP-102"))
                .andExpect(method(HttpMethod.PUT))
                .andExpect(jsonPath("$.update.labels[0].add").value("contacto-77"))
                .andRespond(withNoContent());

        Optional<String> issueKey = jiraService.crearTicketSoporte(contacto);

        assertEquals(Optional.of("SOP-102"), issueKey);
        server.verify();
    }

    @Test
    void crearTicketSoporte_noReintentaEnError5xxParaEvitarDuplicados() {
        Contacto contacto = crearContactoEjemplo(99);

        server.expect(once(), requestTo("https://djuancito.atlassian.net/rest/servicedeskapi/request"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        assertThrows(HttpServerErrorException.InternalServerError.class,
                () -> jiraService.crearTicketSoporte(contacto));
        server.verify();
    }

    @Test
    void crearTicketSoporte_omiteEnvioSiFaltanCredenciales() {
        properties.setApiToken("");
        Contacto contacto = crearContactoEjemplo(10);

        Optional<String> issueKey = jiraService.crearTicketSoporte(contacto);

        assertTrue(issueKey.isEmpty());
        server.verify();
    }

    @Test
    void jiraPropertiesToString_ocultaApiToken() {
        String text = properties.toString();
        assertFalse(text.contains("secreto-super-privado"));
        assertTrue(text.contains("[PROTECTED]"));
    }

    private Contacto crearContactoEjemplo(int id) {
        Contacto c = new Contacto();
        c.setContactoId(id);
        c.setNombre("María López");
        c.setEmail("cliente@correo.com");
        c.setTelefono("999111222");
        c.setMotivo("soporte");
        c.setMensaje("No puedo ver mi pedido reciente");
        c.setFecha(LocalDateTime.of(2026, 12, 3, 16, 0));
        return c;
    }
}
