package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.config.ResendProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class EmailServicioTest {

    private ResendProperties properties;
    private MockRestServiceServer server;
    private EmailServicio emailServicio;

    @BeforeEach
    void setUp() {
        properties = new ResendProperties();
        properties.setApiKey("re_test_secreto_123456");
        properties.setBaseUrl("https://api.resend.com/");
        properties.setFromEmail("Repostería D'Juancito <no-reply@djuancito.com>");

        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        emailServicio = new EmailServicio(properties, builder.build());
    }

    @Test
    void enviarCorreoRecuperacion_enviaPeticionHttpsAResendConMismoDisenoHtml() {
        String enlace = "https://djuancito.onrender.com/restablecer-contrasena?token=abc.def.ghi";

        server.expect(once(), requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer re_test_secreto_123456"))
                .andExpect(jsonPath("$.from").value("Repostería D'Juancito <no-reply@djuancito.com>"))
                .andExpect(jsonPath("$.to[0]").value("cliente@correo.com"))
                .andExpect(jsonPath("$.subject").value("Recuperación de contraseña - Repostería D'Juancito"))
                .andExpect(jsonPath("$.html").value(allOf(
                        containsString("Repostería D'Juancito"),
                        containsString("Donde el Sabor se Convierte en Recuerdo"),
                        containsString("Restablece tu contraseña"),
                        containsString("<strong>Ana</strong>"),
                        containsString("<strong>30 minutos</strong>"),
                        containsString(enlace),
                        containsString("Restablecer contraseña")
                )))
                .andRespond(withSuccess("{\"id\":\"49a3999c-0ce1-4ea6-ab68-afcd6dc2e794\"}", MediaType.APPLICATION_JSON));

        emailServicio.enviarCorreoRecuperacion("cliente@correo.com", "Ana", enlace, 30L);

        server.verify();
    }

    @Test
    void enviarCorreoRecuperacion_sinApiKey_lanzaServiceUnavailableSinLlamarApi() {
        properties.setApiKey("   ");

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                emailServicio.enviarCorreoRecuperacion(
                        "cliente@correo.com",
                        "Ana",
                        "https://djuancito.onrender.com/restablecer-contrasena?token=abc",
                        30L
                ));

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, ex.getStatusCode());
        server.verify();
    }

    @Test
    void enviarCorreoRecuperacion_resendDevuelveError422_lanzaBadGateway() {
        server.expect(once(), requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_ENTITY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"statusCode\":422,\"message\":\"Invalid from field\",\"name\":\"validation_error\"}"));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                emailServicio.enviarCorreoRecuperacion(
                        "cliente@correo.com",
                        "Ana",
                        "https://djuancito.onrender.com/restablecer-contrasena?token=abc",
                        30L
                ));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
        server.verify();
    }

    @Test
    void enviarCorreoRecuperacion_resendDevuelve5xx_lanzaBadGateway() {
        server.expect(once(), requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withServerError());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                emailServicio.enviarCorreoRecuperacion(
                        "cliente@correo.com",
                        "Ana",
                        "https://djuancito.onrender.com/restablecer-contrasena?token=abc",
                        30L
                ));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
        server.verify();
    }

    @Test
    void enviarCorreoRecuperacion_respuestaSinId_lanzaBadGateway() {
        server.expect(once(), requestTo("https://api.resend.com/emails"))
                .andExpect(method(HttpMethod.POST))
                .andRespond(withSuccess("{}", MediaType.APPLICATION_JSON));

        ResponseStatusException ex = assertThrows(ResponseStatusException.class, () ->
                emailServicio.enviarCorreoRecuperacion(
                        "cliente@correo.com",
                        "Ana",
                        "https://djuancito.onrender.com/restablecer-contrasena?token=abc",
                        30L
                ));

        assertEquals(HttpStatus.BAD_GATEWAY, ex.getStatusCode());
        server.verify();
    }

    @Test
    void resendPropertiesToString_ocultaApiKeyYNormalizaValores() {
        String text = properties.toString();
        assertFalse(text.contains("re_test_secreto_123456"));
        assertTrue(text.contains("[PROTECTED]"));
        assertEquals("https://api.resend.com", properties.getNormalizedBaseUrl());
        assertEquals("Repostería D'Juancito <no-reply@djuancito.com>", properties.getResolvedFromEmail());
    }
}
