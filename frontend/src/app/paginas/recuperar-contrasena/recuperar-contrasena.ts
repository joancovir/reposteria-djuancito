import { Component } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { UsuarioService } from '../../servicios/usuario';

@Component({
  selector: 'app-recuperar-contrasena',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './recuperar-contrasena.html',
  styleUrl: './recuperar-contrasena.css'
})
export class RecuperarContrasena {
  recoveryForm: FormGroup;
  cargando: boolean = false;
  mensajeExito: string = '';
  mensajeError: string = '';

  constructor(
    private fb: FormBuilder,
    private usuarioService: UsuarioService
  ) {
    this.recoveryForm = this.fb.group({
      email: ['', [Validators.required, Validators.email]]
    });
  }

  onSubmit(): void {
    if (this.recoveryForm.invalid || this.cargando) {
      this.recoveryForm.markAllAsTouched();
      return;
    }

    this.cargando = true;
    this.mensajeError = '';
    this.mensajeExito = '';

    const email = (this.recoveryForm.value.email || '').trim();
    this.usuarioService.solicitarRecuperacionPassword(email).subscribe({
      next: (resp) => {
        this.cargando = false;
        this.mensajeExito =
          resp?.message ||
          'Si el correo electrónico está registrado, recibirás un enlace para restablecer tu contraseña.';
      },
      error: (err) => {
        this.cargando = false;
        this.mensajeError =
          err?.error?.message ||
          'No se pudo procesar tu solicitud en este momento. Intenta nuevamente.';
      }
    });
  }
}
