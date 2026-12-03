package com.djuancito.reposteria.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Propiedades de configuración para la integración con Jira Service Management.
 * Las credenciales se obtienen exclusivamente mediante variables de entorno.
 */
@Component
@ConfigurationProperties(prefix = "jira")
public class JiraProperties {

    private String baseUrl = "";
    private String email = "";
    private String apiToken = "";
    private String serviceDeskId = "1";
    private String supportRequestTypeId = "1";

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getApiToken() {
        return apiToken;
    }

    public void setApiToken(String apiToken) {
        this.apiToken = apiToken;
    }

    public String getServiceDeskId() {
        return serviceDeskId;
    }

    public void setServiceDeskId(String serviceDeskId) {
        this.serviceDeskId = serviceDeskId;
    }

    public String getSupportRequestTypeId() {
        return supportRequestTypeId;
    }

    public void setSupportRequestTypeId(String supportRequestTypeId) {
        this.supportRequestTypeId = supportRequestTypeId;
    }

    /**
     * Verifica si la URL base, el correo y el API token están configurados.
     */
    public boolean isConfigured() {
        return hasText(baseUrl) && hasText(email) && hasText(apiToken);
    }

    /**
     * Devuelve la URL base normalizada sin barra diagonal final.
     */
    public String getNormalizedBaseUrl() {
        if (baseUrl == null) {
            return "";
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {
        return "JiraProperties{"
                + "baseUrl='" + baseUrl + '\''
                + ", email='" + email + '\''
                + ", apiToken='[PROTECTED]'"
                + ", serviceDeskId='" + serviceDeskId + '\''
                + ", supportRequestTypeId='" + supportRequestTypeId + '\''
                + '}';
    }
}
