import { Component, OnInit } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormBuilder, FormGroup, Validators, ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { UsuarioService } from '../../servicios/usuario';

function passwordMatchValidator(form: FormGroup) {
  const password = form.get('nuevaPassword');
  const confirmPassword = form.get('confirmarPassword');
  if (!password || !confirmPassword || !password.value || !confirmPassword.value) {
    return null;
  }
  return password.value === confirmPassword.value ? null : { passwordMismatch: true };
}

@Component({
  selector: 'app-restablecer-contrasena',
  standalone: true,
  imports: [CommonModule, ReactiveFormsModule, RouterLink],
  templateUrl: './restablecer-contrasena.html',
  styleUrl: './restablecer-contrasena.css'
})
export class RestablecerContrasena implements OnInit {
  resetForm: FormGroup;
  token: string = '';
  verificandoToken: boolean = true;
  tokenValido: boolean = false;
  errorTokenMensaje: string = '';

  cargando: boolean = false;
  mensajeError: string = '';
  mensajeExito: string = '';

  mostrarNuevaPassword: boolean = false;
  mostrarConfirmarPassword: boolean = false;

  constructor(
    private fb: FormBuilder,
    private route: ActivatedRoute,
    private usuarioService: UsuarioService
  ) {
    this.resetForm = this.fb.group(
      {
        nuevaPassword: ['', [Validators.required, Validators.minLength(6)]],
        confirmarPassword: ['', [Validators.required]]
      },
      { validators: passwordMatchValidator }
    );
  }

  ngOnInit(): void {
    this.route.queryParamMap.subscribe((params) => {
      const tokenParam = (params.get('token') || '').trim();
      this.token = tokenParam;
      this.mensajeError = '';
      this.mensajeExito = '';

      if (!tokenParam) {
        this.verificandoToken = false;
        this.tokenValido = false;
        this.errorTokenMensaje = 'El enlace de recuperación es inválido o está incompleto.';
        return;
      }

      this.verificandoToken = true;
      this.tokenValido = false;
      this.errorTokenMensaje = '';

      this.usuarioService.validarTokenRecuperacion(tokenParam).subscribe({
        next: () => {
          this.verificandoToken = false;
          this.tokenValido = true;
        },
        error: (err) => {
          this.verificandoToken = false;
          this.tokenValido = false;
          this.errorTokenMensaje =
            err?.error?.message ||
            'El enlace de recuperación es inválido o ha expirado. Solicita uno nuevo.';
        }
      });
    });
  }

  toggleMostrarNuevaPassword(): void {
    this.mostrarNuevaPassword = !this.mostrarNuevaPassword;
  }

  toggleMostrarConfirmarPassword(): void {
    this.mostrarConfirmarPassword = !this.mostrarConfirmarPassword;
  }

  onSubmit(): void {
    if (this.resetForm.invalid || !this.token || this.cargando) {
      this.resetForm.markAllAsTouched();
      return;
    }

    this.cargando = true;
    this.mensajeError = '';

    const nuevaPassword = this.resetForm.value.nuevaPassword;
    this.usuarioService.restablecerPassword(this.token, nuevaPassword).subscribe({
      next: (resp) => {
        this.cargando = false;
        this.mensajeExito =
          resp?.message ||
          'Tu contraseña ha sido restablecida exitosamente. Ya puedes iniciar sesión.';
      },
      error: (err) => {
        this.cargando = false;
        this.mensajeError =
          err?.error?.message ||
          'No se pudo restablecer la contraseña. Es posible que el enlace haya expirado o ya fuera utilizado.';
      }
    });
  }
}
