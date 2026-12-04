package com.djuancito.reposteria.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Propiedades de configuración para el envío de correos mediante la API HTTPS de Resend.
 * Las credenciales se obtienen exclusivamente mediante variables de entorno.
 */
@Component
@ConfigurationProperties(prefix = "resend")
public class ResendProperties {

    private static final String DEFAULT_BASE_URL = "https://api.resend.com";
    private static final String DEFAULT_FROM_EMAIL = "no-reply@djuancito.com";

    private String apiKey = "";
    private String baseUrl = DEFAULT_BASE_URL;
    private String fromEmail = DEFAULT_FROM_EMAIL;

    public String getApiKey() {
        return apiKey;
    }

    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    public String getFromEmail() {
        return fromEmail;
    }

    public void setFromEmail(String fromEmail) {
        this.fromEmail = fromEmail;
    }

    /**
     * Verifica si la API Key de Resend está configurada.
     */
    public boolean isConfigured() {
        return hasText(apiKey);
    }

    /**
     * Devuelve la URL base de Resend normalizada sin barra diagonal final.
     */
    public String getNormalizedBaseUrl() {
        if (!hasText(baseUrl)) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = baseUrl.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed.isEmpty() ? DEFAULT_BASE_URL : trimmed;
    }

    /**
     * Devuelve el remitente configurado o el valor por defecto si está vacío.
     */
    public String getResolvedFromEmail() {
        return hasText(fromEmail) ? fromEmail.trim() : DEFAULT_FROM_EMAIL;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Override
    public String toString() {
        return "ResendProperties{"
                + "apiKey='[PROTECTED]'"
                + ", baseUrl='" + getNormalizedBaseUrl() + '\''
                + ", fromEmail='" + getResolvedFromEmail() + '\''
                + '}';
    }
}
