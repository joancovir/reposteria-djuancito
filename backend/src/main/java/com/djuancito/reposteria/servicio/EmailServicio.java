package com.djuancito.reposteria.servicio;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;

import java.nio.charset.StandardCharsets;

@Service
public class EmailServicio {

    private static final Logger log = LoggerFactory.getLogger(EmailServicio.class);

    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final String mailHost;
    private final String mailUsername;
    private final String fromEmail;

    @Autowired
    public EmailServicio(
            ObjectProvider<JavaMailSender> mailSenderProvider,
            @Value("${spring.mail.host:}") String mailHost,
            @Value("${spring.mail.username:}") String mailUsername,
            @Value("${app.password-reset.from-email:no-reply@djuancito.com}") String fromEmail) {
        this.mailSenderProvider = mailSenderProvider;
        this.mailHost = mailHost;
        this.mailUsername = mailUsername;
        this.fromEmail = fromEmail;
    }

    /**
     * Envía el correo de recuperación de contraseña si el servidor SMTP está configurado.
     * No registra tokens ni enlaces sensibles en los logs.
     */
    public void enviarCorreoRecuperacion(String destinatario, String nombreUsuario, String enlaceRecuperacion, long minutosExpiracion) {
        JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
        if (mailSender == null || mailHost == null || mailHost.isBlank()) {
            log.warn("SMTP no configurado (MAIL_HOST vacío). No se pudo enviar el correo de recuperación.");
            return;
        }

        try {
            MimeMessage mimeMessage = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, StandardCharsets.UTF_8.name());

            String remitente = resolverRemitente();
            helper.setFrom(remitente);
            helper.setTo(destinatario);
            helper.setSubject("Recuperación de contraseña - Repostería D'Juancito");
            helper.setText(construirHtmlRecuperacion(nombreUsuario, enlaceRecuperacion, minutosExpiracion), true);

            mailSender.send(mimeMessage);
            log.info("Correo de recuperación enviado correctamente.");
        } catch (Exception ex) {
            log.error("Error al enviar el correo de recuperación por SMTP: {}", ex.getMessage());
        }
    }

    private String resolverRemitente() {
        if (fromEmail != null && !fromEmail.isBlank()) {
            return fromEmail.trim();
        }
        if (mailUsername != null && !mailUsername.isBlank()) {
            return mailUsername.trim();
        }
        return "no-reply@djuancito.com";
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
