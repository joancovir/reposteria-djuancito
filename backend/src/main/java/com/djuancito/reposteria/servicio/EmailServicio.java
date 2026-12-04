package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.config.ResendProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.HtmlUtils;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class EmailServicio {

    private static final Logger log = LoggerFactory.getLogger(EmailServicio.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final String EMAIL_SEND_ERROR_MESSAGE =
            "No se pudo enviar el correo de recuperación en este momento. Intenta nuevamente más tarde.";

    private final ResendProperties resendProperties;
    private final RestClient restClient;

    @Autowired
    public EmailServicio(ResendProperties resendProperties, RestClient.Builder restClientBuilder) {
        this(resendProperties, restClientBuilder.clone()
                .requestFactory(createRequestFactory())
                .build());
    }

    EmailServicio(ResendProperties resendProperties, RestClient restClient) {
        this.resendProperties = resendProperties;
        this.restClient = restClient;
    }

    private static SimpleClientHttpRequestFactory createRequestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(10).toMillis());
        return factory;
    }

    /**
     * Envía el correo de recuperación de contraseña mediante la API HTTPS de Resend.
     * No registra tokens, enlaces sensibles, contraseñas ni claves API en los logs.
     */
    public void enviarCorreoRecuperacion(String destinatario, String nombreUsuario, String enlaceRecuperacion, long minutosExpiracion) {
        if (resendProperties == null || !resendProperties.isConfigured()) {
            log.error("Resend no está configurado (RESEND_API_KEY vacío). No se pudo enviar el correo de recuperación.");
            throw new ResponseStatusException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "El servicio de correo no está disponible en este momento. Intenta nuevamente más tarde."
            );
        }

        if (!hasText(destinatario) || !hasText(enlaceRecuperacion)) {
            log.error("Parámetros inválidos al intentar enviar el correo de recuperación.");
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "No se pudo procesar el envío del correo.");
        }

        String remitente = resendProperties.getResolvedFromEmail();
        String endpoint = resendProperties.getNormalizedBaseUrl() + "/emails";

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("from", remitente);
        payload.put("to", List.of(destinatario.trim()));
        payload.put("subject", "Recuperación de contraseña - Repostería D'Juancito");
        payload.put("html", construirHtmlRecuperacion(nombreUsuario, enlaceRecuperacion, minutosExpiracion));

        try {
            JsonNode response = restClient.post()
                    .uri(endpoint)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + resendProperties.getApiKey().trim())
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);

            String emailId = response != null ? response.path("id").asText(null) : null;
            if (!hasText(emailId)) {
                log.error("Resend respondió sin identificador de correo (id) al enviar el correo de recuperación.");
                throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, EMAIL_SEND_ERROR_MESSAGE);
            }

            log.info("Correo de recuperación enviado correctamente mediante Resend. emailId={}", emailId);
        } catch (ResponseStatusException ex) {
            throw ex;
        } catch (RestClientResponseException ex) {
            String detalleSeguro = extraerDetalleErrorSeguro(ex.getResponseBodyAsString());
            log.error("Resend devolvió un error al enviar el correo de recuperación (HTTP {}, detalle={})",
                    ex.getStatusCode().value(), detalleSeguro, ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, EMAIL_SEND_ERROR_MESSAGE, ex);
        } catch (RestClientException ex) {
            log.error("Error de comunicación HTTPS con Resend al enviar el correo de recuperación", ex);
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, EMAIL_SEND_ERROR_MESSAGE, ex);
        } catch (Exception ex) {
            log.error("Error inesperado al enviar el correo de recuperación mediante Resend", ex);
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, EMAIL_SEND_ERROR_MESSAGE, ex);
        }
    }

    private String extraerDetalleErrorSeguro(String responseBody) {
        if (!hasText(responseBody)) {
            return "sin detalle";
        }
        String detalle;
        try {
            JsonNode root = OBJECT_MAPPER.readTree(responseBody);
            String name = root.path("name").asText("");
            String message = root.path("message").asText("");
            if (hasText(name) || hasText(message)) {
                detalle = (hasText(name) ? name : "error") + ": " + (hasText(message) ? message : "sin mensaje");
            } else {
                detalle = responseBody;
            }
        } catch (Exception ignored) {
            detalle = responseBody;
        }

        String apiKey = resendProperties != null ? resendProperties.getApiKey() : null;
        if (hasText(apiKey)) {
            detalle = detalle.replace(apiKey.trim(), "[PROTECTED]");
        }
        detalle = detalle.replaceAll("[\\r\\n]+", " ").trim();
        return detalle.length() > 300 ? detalle.substring(0, 300) + "..." : detalle;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String construirHtmlRecuperacion(String nombreUsuario, String enlaceRecuperacion, long minutosExpiracion) {
        String nombreSeguro = (nombreUsuario != null && !nombreUsuario.isBlank())
                ? HtmlUtils.htmlEscape(nombreUsuario.trim())
                : "cliente";
        String enlaceSeguro = HtmlUtils.htmlEscape(enlaceRecuperacion);

        return """
                <!DOCTYPE html>
                <html lang="es">
                <body style="margin:0;padding:0;background-color:#fffaf5;font-family:Arial,sans-serif;color:#2f2f2f;">
                  <table width="100%%" cellpadding="0" cellspacing="0" style="padding:24px 12px;">
                    <tr>
                      <td align="center">
                        <table width="100%%" cellpadding="0" cellspacing="0" style="max-width:560px;background:#ffffff;border-radius:14px;border:1px solid #f4dfd0;overflow:hidden;">
                          <tr>
                            <td style="background-color:#fdf6f2;padding:24px;text-align:center;border-bottom:1px solid #f4dfd0;">
                              <h1 style="margin:0;color:#eb7221;font-size:24px;">Repostería D'Juancito</h1>
                              <p style="margin:6px 0 0;color:#6c6c6c;font-size:13px;">"Donde el Sabor se Convierte en Recuerdo"</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:28px 24px;">
                              <h2 style="margin:0 0 12px;font-size:20px;color:#2f2f2f;">Restablece tu contraseña</h2>
                              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;">
                                Hola <strong>%s</strong>, recibimos una solicitud para restablecer la contraseña de tu cuenta.
                              </p>
                              <p style="margin:0 0 24px;font-size:15px;line-height:1.6;">
                                Haz clic en el siguiente botón para crear una nueva contraseña. Este enlace expirará en <strong>%d minutos</strong> y solo puede utilizarse una vez.
                              </p>
                              <div style="text-align:center;margin:28px 0;">
                                <a href="%s" style="display:inline-block;background-color:#eb7221;color:#ffffff;text-decoration:none;font-weight:bold;padding:14px 28px;border-radius:8px;font-size:15px;">
                                  Restablecer contraseña
                                </a>
                              </div>
                              <p style="margin:0 0 8px;font-size:13px;color:#6c6c6c;">
                                Si el botón no funciona, copia y pega este enlace en tu navegador:
                              </p>
                              <p style="margin:0 0 20px;font-size:12px;word-break:break-all;color:#eb7221;">
                                %s
                              </p>
                              <p style="margin:0;font-size:13px;color:#777777;line-height:1.5;">
                                Si no solicitaste este cambio, puedes ignorar este correo. Tu contraseña actual seguirá funcionando sin cambios.
                              </p>
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(nombreSeguro, minutosExpiracion, enlaceSeguro, enlaceSeguro);
    }
}
