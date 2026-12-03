package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.config.JiraProperties;
import com.djuancito.reposteria.entidad.Contacto;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cliente HTTP hacia Jira Service Management Cloud usando Spring RestClient.
 */
@Service
public class JiraService {

    private static final Logger log = LoggerFactory.getLogger(JiraService.class);
    private static final String LABEL_PREFIX = "contacto-";

    private final JiraProperties jiraProperties;
    private final RestClient restClient;

    @Autowired
    public JiraService(JiraProperties jiraProperties, RestClient.Builder restClientBuilder) {
        this(jiraProperties, restClientBuilder.clone()
                .requestFactory(createRequestFactory())
                .build());
    }

    JiraService(JiraProperties jiraProperties, RestClient restClient) {
        this.jiraProperties = jiraProperties;
        this.restClient = restClient;
    }

    private static SimpleClientHttpRequestFactory createRequestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) Duration.ofSeconds(5).toMillis());
        factory.setReadTimeout((int) Duration.ofSeconds(10).toMillis());
        return factory;
    }

    /**
     * Crea un ticket de soporte en Jira Service Management y lo etiqueta con {@code contacto-{contactoId}}.
     * No realiza reintentos ante timeouts o errores 5xx para evitar tickets duplicados.
     *
     * @param contacto consulta previamente guardada en MySQL con su {@code contactoId} asignado.
     * @return {@code issueKey} creado en Jira (por ejemplo {@code SUP-12}) si la creación tuvo éxito.
     */
    public Optional<String> crearTicketSoporte(Contacto contacto) {
        if (contacto == null || contacto.getContactoId() == null) {
            log.warn("Se omitió la creación en Jira porque contactoId es nulo.");
            return Optional.empty();
        }
        if (!jiraProperties.isConfigured()) {
            log.warn("Integración con Jira deshabilitada o incompleta (faltan variables JIRA_BASE_URL, JIRA_EMAIL o JIRA_API_TOKEN). Se conservó contactoId={}.",
                    contacto.getContactoId());
            return Optional.empty();
        }

        String authHeader = buildBasicAuthHeader();
        String baseUrl = jiraProperties.getNormalizedBaseUrl();
        String label = LABEL_PREFIX + contacto.getContactoId();

        JsonNode createdIssue = sendCreateRequestWithSafeCustomerFallback(baseUrl, authHeader, contacto);
        if (createdIssue == null) {
            return Optional.empty();
        }

        String issueKey = createdIssue.path("issueKey").asText(null);
        if (issueKey == null || issueKey.isBlank()) {
            log.warn("Jira respondió sin issueKey para contactoId={}.", contacto.getContactoId());
            return Optional.empty();
        }

        log.info("Ticket Jira {} creado para contactoId={}.", issueKey, contacto.getContactoId());
        attachCorrelationLabel(baseUrl, authHeader, issueKey, label, contacto.getContactoId());
        return Optional.of(issueKey);
    }

    private JsonNode sendCreateRequestWithSafeCustomerFallback(String baseUrl, String authHeader, Contacto contacto) {
        boolean hasEmail = contacto.getEmail() != null && !contacto.getEmail().isBlank();
        try {
            return postServiceDeskRequest(baseUrl, authHeader, contacto, hasEmail);
        } catch (HttpClientErrorException.BadRequest | HttpClientErrorException.Forbidden ex) {
            // Solo un 400/403 con raiseOnBehalfOf garantiza que Jira rechazó crear el ticket.
            // Si el portal JSM no permite crear/actuar en nombre de ese correo externo, reintentamos una vez sin raiseOnBehalfOf.
            if (!hasEmail) {
                throw ex;
            }
            log.warn("Jira rechazó raiseOnBehalfOf para contactoId={} (HTTP {}). Reintentando sin raiseOnBehalfOf.",
                    contacto.getContactoId(), ex.getStatusCode().value());
            return postServiceDeskRequest(baseUrl, authHeader, contacto, false);
        }
    }

    private JsonNode postServiceDeskRequest(
            String baseUrl,
            String authHeader,
            Contacto contacto,
            boolean includeRaiseOnBehalfOf) {

        Map<String, Object> fieldValues = new LinkedHashMap<>();
        fieldValues.put("summary", buildSummary(contacto));
        fieldValues.put("description", buildDescription(contacto));

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("serviceDeskId", jiraProperties.getServiceDeskId());
        body.put("requestTypeId", jiraProperties.getSupportRequestTypeId());
        if (includeRaiseOnBehalfOf && contacto.getEmail() != null && !contacto.getEmail().isBlank()) {
            body.put("raiseOnBehalfOf", contacto.getEmail().trim());
        }
        body.put("requestFieldValues", fieldValues);

        return restClient.post()
                .uri(baseUrl + "/rest/servicedeskapi/request")
                .header(HttpHeaders.AUTHORIZATION, authHeader)
                .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);
    }

    private void attachCorrelationLabel(
            String baseUrl,
            String authHeader,
            String issueKey,
            String label,
            Integer contactoId) {
        Map<String, Object> body = Map.of(
                "update", Map.of(
                        "labels", List.of(Map.of("add", label))
                )
        );
        try {
            restClient.put()
                    .uri(baseUrl + "/rest/api/3/issue/{issueKey}", issueKey)
                    .header(HttpHeaders.AUTHORIZATION, authHeader)
                    .header(HttpHeaders.ACCEPT, MediaType.APPLICATION_JSON_VALUE)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            log.info("Etiqueta '{}' asignada al ticket Jira {} (contactoId={}).", label, issueKey, contactoId);
        } catch (Exception ex) {
            log.warn("El ticket {} fue creado para contactoId={}, pero falló la asignación de la etiqueta '{}': {}",
                    issueKey, contactoId, label, ex.getMessage());
        }
    }

    private String buildBasicAuthHeader() {
        String raw = jiraProperties.getEmail().trim() + ":" + jiraProperties.getApiToken().trim();
        String encoded = Base64.getEncoder().encodeToString(raw.getBytes(StandardCharsets.UTF_8));
        return "Basic " + encoded;
    }

    private String buildSummary(Contacto contacto) {
        String nombre = hasText(contacto.getNombre()) ? contacto.getNombre().trim() : "Cliente";
        String summary = String.format("[CONTACTO-%d] Soporte - %s", contacto.getContactoId(), nombre)
                .replaceAll("[\\r\\n]+", " ");
        return summary.length() > 255 ? summary.substring(0, 255) : summary;
    }

    private String buildDescription(Contacto contacto) {
        return "Solicitud registrada desde Repostería D'Juancito\n\n"
                + "Contacto ID: " + contacto.getContactoId() + "\n"
                + "Nombre: " + defaultText(contacto.getNombre(), "No especificado") + "\n"
                + "Correo: " + defaultText(contacto.getEmail(), "No especificado") + "\n"
                + "Teléfono: " + defaultText(contacto.getTelefono(), "No especificado") + "\n"
                + "Motivo: " + defaultText(contacto.getMotivo(), "soporte") + "\n"
                + "Fecha: " + (contacto.getFecha() != null ? contacto.getFecha().toString() : "N/A") + "\n\n"
                + "Mensaje del cliente:\n"
                + defaultText(contacto.getMensaje(), "");
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String defaultText(String value, String fallback) {
        return hasText(value) ? value.trim() : fallback;
    }
}
