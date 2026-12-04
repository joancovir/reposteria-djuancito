import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter } from '@angular/router';
import { of, throwError } from 'rxjs';
import { RestablecerContrasena } from './restablecer-contrasena';
import { UsuarioService } from '../../servicios/usuario';

describe('RestablecerContrasena', () => {
  let component: RestablecerContrasena;
  let fixture: ComponentFixture<RestablecerContrasena>;
  let usuarioServiceSpy: jasmine.SpyObj<UsuarioService>;

  function configurarTest(token: string) {
    return TestBed.configureTestingModule({
      imports: [RestablecerContrasena],
      providers: [
        provideRouter([]),
        { provide: UsuarioService, useValue: usuarioServiceSpy },
        {
          provide: ActivatedRoute,
          useValue: { queryParamMap: of(convertToParamMap(token ? { token } : {})) }
        }
      ]
    }).compileComponents();
  }

  beforeEach(() => {
    usuarioServiceSpy = jasmine.createSpyObj('UsuarioService', [
      'validarTokenRecuperacion',
      'restablecerPassword'
    ]);
  });

  it('debe mostrar el formulario cuando el token es válido y alternar los iconos de ojo sin borrar valores', async () => {
    usuarioServiceSpy.validarTokenRecuperacion.and.returnValue(of({ valid: true, message: 'OK' }));
    usuarioServiceSpy.restablecerPassword.and.returnValue(of({ message: 'Contraseña actualizada' }));

    await configurarTest('token-valido-123');
    fixture = TestBed.createComponent(RestablecerContrasena);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.tokenValido).toBeTrue();

    const nuevaInput: HTMLInputElement = fixture.nativeElement.querySelector('#nuevaPassword');
    const confirmarInput: HTMLInputElement = fixture.nativeElement.querySelector('#confirmarPassword');
    const toggleButtons: NodeListOf<HTMLButtonElement> = fixture.nativeElement.querySelectorAll('.btn-toggle-password');

    component.resetForm.patchValue({
      nuevaPassword: 'NuevaPassword1',
      confirmarPassword: 'NuevaPassword1'
    });
    fixture.detectChanges();

    expect(nuevaInput.type).toBe('password');
    expect(confirmarInput.type).toBe('password');

    toggleButtons[0].click();
    toggleButtons[1].click();
    fixture.detectChanges();

    expect(nuevaInput.type).toBe('text');
    expect(confirmarInput.type).toBe('text');
    expect(component.resetForm.value.nuevaPassword).toBe('NuevaPassword1');
    expect(component.resetForm.value.confirmarPassword).toBe('NuevaPassword1');

    component.onSubmit();
    expect(usuarioServiceSpy.restablecerPassword).toHaveBeenCalledWith('token-valido-123', 'NuevaPassword1');
    expect(component.mensajeExito).toContain('Contraseña actualizada');
  });

  it('debe mostrar mensaje claro si el enlace expiró o es inválido', async () => {
    usuarioServiceSpy.validarTokenRecuperacion.and.returnValue(
      throwError(() => ({ error: { message: 'El enlace de recuperación ha expirado. Solicita uno nuevo.' } }))
    );

    await configurarTest('token-expirado');
    fixture = TestBed.createComponent(RestablecerContrasena);
    component = fixture.componentInstance;
    fixture.detectChanges();

    expect(component.tokenValido).toBeFalse();
    expect(component.errorTokenMensaje).toContain('expirado');
  });
});
