package com.djuancito.reposteria.servicio;

import com.djuancito.reposteria.entidad.EstadoPago;
import com.djuancito.reposteria.entidad.MetodoPago;
import com.djuancito.reposteria.entidad.Pago;
import com.djuancito.reposteria.entidad.Pedido;
import com.djuancito.reposteria.entidad.TipoPago;
import com.djuancito.reposteria.repositorio.PedidoRepositorio;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PedidoServicioTest {

    @Mock
    private PedidoRepositorio pedidoRepo;

    @InjectMocks
    private PedidoServicio pedidoServicio;

    @Test
    void registrarPagoGarantia_actualizaPagoPendienteExistenteSinDuplicar() {
        Pedido pedido = new Pedido();
        pedido.setPedidoId(10);
        pedido.setTotal(new BigDecimal("100.00"));
        pedido.setGarantiaPagada(new BigDecimal("50.00"));

        Pago pendiente = new Pago();
        pendiente.setPagoId(7);
        pendiente.setPedido(pedido);
        pendiente.setTipoPago(TipoPago.GARANTIA);
        pendiente.setMetodo(MetodoPago.yape);
        pendiente.setCodigoOperacion("PENDIENTE_VALIDACION");
        pendiente.setEstado(EstadoPago.pendiente_validacion);

        pedido.setPagos(new ArrayList<>(List.of(pendiente)));

        when(pedidoRepo.findById(10)).thenReturn(Optional.of(pedido));
        when(pedidoRepo.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));

        Pago resultado = pedidoServicio.registrarPagoGarantia(10, "OP-998877", MetodoPago.plin);

        assertNotNull(resultado);
        assertEquals(1, pedido.getPagos().size());
        assertEquals(MetodoPago.plin, resultado.getMetodo());
        assertEquals("OP-998877", resultado.getCodigoOperacion());
        assertEquals(new BigDecimal("50.00"), resultado.getMontoAbonado());
    }

    @Test
    void registrarPagoGarantia_creaPagoYActualizaGarantiaSiPedidoTeniaCero() {
        Pedido pedido = new Pedido();
        pedido.setPedidoId(25);
        pedido.setTotal(new BigDecimal("120.00"));
        pedido.setGarantiaPagada(BigDecimal.ZERO);
        pedido.setMontoGarantia(new BigDecimal("60.00"));
        pedido.setPagos(new ArrayList<>());

        when(pedidoRepo.findById(25)).thenReturn(Optional.of(pedido));
        when(pedidoRepo.save(any(Pedido.class))).thenAnswer(inv -> inv.getArgument(0));

        Pago resultado = pedidoServicio.registrarPagoGarantia(25, "OP-123456", MetodoPago.yape);

        assertNotNull(resultado);
        assertEquals(1, pedido.getPagos().size());
        assertEquals(new BigDecimal("60.00"), resultado.getMontoAbonado());
        assertEquals(new BigDecimal("60.00"), pedido.getGarantiaPagada());
        assertEquals(new BigDecimal("60.00"), pedido.getResto());
    }
}
