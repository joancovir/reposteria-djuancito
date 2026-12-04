import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { RecuperarContrasena } from './recuperar-contrasena';
import { UsuarioService } from '../../servicios/usuario';

describe('RecuperarContrasena', () => {
  let component: RecuperarContrasena;
  let fixture: ComponentFixture<RecuperarContrasena>;
  let usuarioServiceSpy: jasmine.SpyObj<UsuarioService>;

  beforeEach(async () => {
    usuarioServiceSpy = jasmine.createSpyObj('UsuarioService', ['solicitarRecuperacionPassword']);
    usuarioServiceSpy.solicitarRecuperacionPassword.and.returnValue(
      of({ message: 'Si el correo electrónico está registrado, recibirás un enlace para restablecer tu contraseña.' })
    );

    await TestBed.configureTestingModule({
      imports: [RecuperarContrasena],
      providers: [
        provideRouter([]),
        { provide: UsuarioService, useValue: usuarioServiceSpy }
      ]
    }).compileComponents();

    fixture = TestBed.createComponent(RecuperarContrasena);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('debe crearse correctamente', () => {
    expect(component).toBeTruthy();
  });

  it('debe enviar la solicitud y mostrar mensaje neutro sin revelar si existe el correo', () => {
    component.recoveryForm.setValue({ email: 'cliente@correo.com' });
    component.onSubmit();
    fixture.detectChanges();

    expect(usuarioServiceSpy.solicitarRecuperacionPassword).toHaveBeenCalledWith('cliente@correo.com');
    expect(component.mensajeExito).toContain('Si el correo electrónico está registrado');
  });
});
