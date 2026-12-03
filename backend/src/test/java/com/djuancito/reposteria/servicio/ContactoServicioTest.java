package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.entidad.Contacto;
import com.djuancito.reposteria.entidad.Usuario;
import com.djuancito.reposteria.repositorio.ContactoRepositorio;
import com.djuancito.reposteria.repositorio.UsuarioRepositorio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContactoServicioTest {

    @Mock
    private ContactoRepositorio contactoRepositorio;

    @Mock
    private UsuarioRepositorio usuarioRepositorio;

    @Mock
    private JiraService jiraService;

    @InjectMocks
    private ContactoServicio contactoServicio;

    @Test
    void guardarMensajeSoporteAutenticado_autocompletaGuardaPrimeroYEnviaAJira() {
        Usuario usuario = new Usuario();
        usuario.setNombre("Carlos Pérez");
        usuario.setEmail("carlos@correo.com");
        usuario.setTelefono("987654321");

        Contacto entrada = new Contacto();
        entrada.setMotivo("soporte");
        entrada.setMensaje("Tengo un problema con la entrega");

        when(usuarioRepositorio.findByEmail("carlos@correo.com")).thenReturn(Optional.of(usuario));
        when(contactoRepositorio.save(any(Contacto.class))).thenAnswer(inv -> {
            Contacto c = inv.getArgument(0);
            c.setContactoId(15);
            return c;
        });
        when(jiraService.crearTicketSoporte(any(Contacto.class))).thenReturn(Optional.of("SOP-15"));

        Contacto resultado = contactoServicio.guardarMensaje(entrada, "carlos@correo.com");

        assertEquals(15, resultado.getContactoId());
        assertEquals("Carlos Pérez", resultado.getNombre());
        assertEquals("carlos@correo.com", resultado.getEmail());
        assertEquals("987654321", resultado.getTelefono());
        assertNotNull(resultado.getFecha());

        InOrder orden = inOrder(contactoRepositorio, jiraService);
        orden.verify(contactoRepositorio).save(entrada);
        orden.verify(jiraService).crearTicketSoporte(resultado);
    }

    @Test
    void guardarMensajeSoporte_siJiraFallaConservaConsultaEnMySQL() {
        Contacto entrada = new Contacto();
        entrada.setNombre("Ana");
        entrada.setEmail("ana@correo.com");
        entrada.setMotivo("soporte");
        entrada.setMensaje("Falla en pago");

        when(contactoRepositorio.save(any(Contacto.class))).thenAnswer(inv -> {
            Contacto c = inv.getArgument(0);
            c.setContactoId(20);
            return c;
        });
        when(jiraService.crearTicketSoporte(any(Contacto.class)))
                .thenThrow(new RuntimeException("Jira temporalmente caído"));

        Contacto resultado = contactoServicio.guardarMensaje(entrada, null);

        assertEquals(20, resultado.getContactoId());
        verify(contactoRepositorio).save(entrada);
        verify(jiraService).crearTicketSoporte(resultado);
    }

    @Test
    void guardarMensajeCotizacionOPublico_noEnviaAJira() {
        Contacto entrada = new Contacto();
        entrada.setNombre("Visitante");
        entrada.setEmail("visitante@correo.com");
        entrada.setMotivo("cotizacion");
        entrada.setMensaje("Quiero cotizar una torta");

        when(contactoRepositorio.save(any(Contacto.class))).thenAnswer(inv -> {
            Contacto c = inv.getArgument(0);
            c.setContactoId(30);
            return c;
        });

        Contacto resultado = contactoServicio.guardarMensaje(entrada, null);

        assertEquals(30, resultado.getContactoId());
        verify(contactoRepositorio).save(entrada);
        verify(jiraService, never()).crearTicketSoporte(any());
    }
}
