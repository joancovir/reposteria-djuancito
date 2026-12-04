package com.djuancito.reposteria.entidad.dto;

public class PasswordResetRequestDTO {

    private String token;
    private String nuevaPassword;

    public String getToken() {
        return token;
    }

    public void setToken(String token) {
        this.token = token;
    }

    public String getNuevaPassword() {
        return nuevaPassword;
    }

    public void setNuevaPassword(String nuevaPassword) {
        this.nuevaPassword = nuevaPassword;
    }

    @Override
    public String toString() {
        return "PasswordResetRequestDTO{token='[PROTECTED]', nuevaPassword='[PROTECTED]'}";
    }
}
