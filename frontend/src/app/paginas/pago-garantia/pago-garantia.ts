import { Component, HostListener, OnInit } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { environment } from '../../../../src/environments/environment';

interface QrPago {
  id: number;
  tipo: string;
  imagenUrl: string;
  telefono: string;
  nombrePropietario?: string;
}

@Component({
  selector: 'app-pago-garantia',
  standalone: true,
  imports: [CommonModule, RouterLink, FormsModule],
  templateUrl: './pago-garantia.html',
  styleUrls: ['./pago-garantia.css']
})
export class PagoGarantia implements OnInit {
  garantia = 0;
  resto = 0;
  pedidoId: number | null = null;
  qrList: QrPago[] = [];
  qrAmpliado = '';
  codigoOperacion = '';
  metodoSeleccionado: 'yape' | 'plin' = 'yape';

  cargandoQr = true;
  errorCargaQr: string | null = null;
  errorPedido: string | null = null;
  procesandoPago = false;
  errorPago: string | null = null;
  mostrarModalQr = false;
  mostrarModalExito = false;

  private apiUrl = environment.apiUrl;

  constructor(private http: HttpClient, private router: Router) {}

  ngOnInit() {
    this.inicializarCheckout();
  }

  @HostListener('document:keydown.escape')
  onEscapeKey() {
    if (this.mostrarModalQr) {
      this.cerrarQr();
    } else if (this.mostrarModalExito) {
      this.cerrarModalExito();
    }
  }

  inicializarCheckout() {
    this.errorPedido = null;
    this.errorPago = null;
    this.cargarDatosPedido();
    if (!this.errorPedido) {
      this.cargarQrDesdeBackend();
    }
  }

  reintentarCheckout() {
    this.inicializarCheckout();
  }

  cargarDatosPedido() {
    const pagoStr = localStorage.getItem('pago_garantia');
    if (!pagoStr) {
      this.errorPedido = 'No encontramos un pedido pendiente de pago. Vuelve a tu carrito o revisa tus pedidos.';
      this.cargandoQr = false;
      return;
    }
    try {
      const pago = JSON.parse(pagoStr);
      this.pedidoId = pago.pedidoId || null;
      this.garantia = Number(pago.garantia) || 0;
      this.resto = Number(pago.resto) || 0;
      if (!this.pedidoId) {
        throw new Error('Pedido sin identificador');
      }
    } catch {
      this.errorPedido = 'Los datos del pedido están incompletos o dañados. Vuelve a tu carrito para intentarlo de nuevo.';
      this.cargandoQr = false;
    }
  }

  cargarQrDesdeBackend() {
    this.cargandoQr = true;
    this.errorCargaQr = null;
    this.http.get<QrPago[]>(`${this.apiUrl}/config/qr/activos`).subscribe({
      next: (data) => {
        this.qrList = Array.isArray(data) ? data : [];
        this.cargandoQr = false;
        if (this.qrList.length === 0) {
          this.errorCargaQr = 'No hay métodos de pago QR disponibles en este momento.';
        }
      },
      error: (err) => {
        console.error('Error cargando QR activos:', err);
        this.cargandoQr = false;
        this.errorCargaQr = 'No pudimos conectar con el servicio de pagos para mostrar los códigos QR. Revisa tu conexión e inténtalo de nuevo.';
      }
    });
  }

  confirmarPagoGarantia() {
    this.errorPago = null;

    if (!this.codigoOperacion?.trim()) {
      this.errorPago = 'Por favor ingresa el código de operación de tu transferencia.';
      return;
    }
    if (!this.pedidoId) {
      this.errorPago = 'No se encontró un pedido válido para asociar este pago.';
      return;
    }
    if (this.procesandoPago) {
      return;
    }

    this.procesandoPago = true;
    this.http.post(`${this.apiUrl}/pedidos/${this.pedidoId}/pago-garantia`, {
      codigoOperacion: this.codigoOperacion.trim(),
      metodo: this.metodoSeleccionado
    }).subscribe({
      next: () => {
        this.procesandoPago = false;
        this.mostrarExito();
      },
      error: (err) => {
        this.procesandoPago = false;
        console.error('Error confirmando pago:', err);
        if (err.status === 401 || err.status === 403) {
          this.errorPago = 'Tu sesión expiró o no tienes permisos para confirmar este pago. Inicia sesión e inténtalo de nuevo.';
          return;
        }
        const msg = typeof err.error === 'string'
          ? err.error
          : (err.error?.message || 'No pudimos registrar tu pago en este momento. Inténtalo de nuevo.');
        this.errorPago = msg;
      }
    });
  }

  abrirQr(url: string) {
    this.qrAmpliado = url;
    this.mostrarModalQr = true;
  }

  cerrarQr() {
    this.mostrarModalQr = false;
  }

  mostrarExito() {
    localStorage.removeItem('pago_garantia');
    this.mostrarModalExito = true;
  }

  cerrarModalExito() {
    this.mostrarModalExito = false;
  }

  irAMisPedidos() {
    this.mostrarModalExito = false;
    this.router.navigate(['/cliente/historial-pedidos']);
  }
}
