package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.entidad.Contacto;
import com.djuancito.reposteria.repositorio.ContactoRepositorio;
import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class ContactoServicio {

    private static final Logger log = LoggerFactory.getLogger(ContactoServicio.class);
    private static final String MOTIVO_SOPORTE = "soporte";

    @Autowired
    private ContactoRepositorio contactoRepositorio;

    @Autowired
    private UsuarioRepositorio usuarioRepositorio;

    @Autowired
    private JiraService jiraService;

    public Contacto guardarMensaje(Contacto contacto) {
        return guardarMensaje(contacto, null);
    }

    /**
     * Guarda la consulta en MySQL primero (autocompletando datos si el usuario está autenticado)
     * y, si el motivo es {@code soporte}, crea el ticket en Jira Service Management sin revertir
     * el guardado local ante errores de Jira.
     */
    public Contacto guardarMensaje(Contacto contacto, String emailAutenticado) {
        completarDatosUsuarioAutenticado(contacto, emailAutenticado);
        if (contacto.getFecha() == null) {
            contacto.setFecha(LocalDateTime.now());
        }

        Contacto guardado = contactoRepositorio.save(contacto);

        if (esMotivoSoporte(guardado.getMotivo())) {
            try {
                jiraService.crearTicketSoporte(guardado);
            } catch (Exception ex) {
                log.error("Error al enviar contactoId={} a Jira. La consulta se conservó en MySQL: {}",
                        guardado.getContactoId(), ex.getMessage());
            }
        }

        return guardado;
    }

    private void completarDatosUsuarioAutenticado(Contacto contacto, String emailAutenticado) {
        if (!hasText(emailAutenticado)) {
            return;
        }
        usuarioRepositorio.findByEmail(emailAutenticado).ifPresentOrElse(usuario -> {
            if (!hasText(contacto.getEmail())) {
                contacto.setEmail(usuario.getEmail());
            }
            if (!hasText(contacto.getNombre())) {
                contacto.setNombre(usuario.getNombre());
            }
            if (!hasText(contacto.getTelefono()) && hasText(usuario.getTelefono())) {
                contacto.setTelefono(usuario.getTelefono());
            }
        }, () -> {
            if (!hasText(contacto.getEmail())) {
                contacto.setEmail(emailAutenticado);
            }
        });
    }

    private boolean esMotivoSoporte(String motivo) {
        return motivo != null && MOTIVO_SOPORTE.equalsIgnoreCase(motivo.trim());
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
    
    public List<Contacto> obtenerPorEmail(String email) {
    return contactoRepositorio.findByEmailOrderByFechaDesc(email);
    }

    public Optional<Contacto> obtenerPorId(Integer contactoId) {
        return contactoRepositorio.findById(contactoId);
    }

    public List<Contacto> obtenerTodasLasConsultas() {
        return contactoRepositorio.findAllByOrderByFechaDesc();
    }    
}