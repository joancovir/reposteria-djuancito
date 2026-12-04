import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';

import { IniciarSesion } from './iniciar-sesion';

describe('IniciarSesion', () => {
  let component: IniciarSesion;
  let fixture: ComponentFixture<IniciarSesion>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [IniciarSesion],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();

    fixture = TestBed.createComponent(IniciarSesion);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('debe alternar visibilidad de contraseña sin borrar el valor ingresado', () => {
    const input: HTMLInputElement = fixture.nativeElement.querySelector('#password');
    const toggleBtn: HTMLButtonElement = fixture.nativeElement.querySelector('.btn-toggle-password');
    const icon: HTMLElement = toggleBtn.querySelector('i')!;

    component.loginForm.get('password')?.setValue('MiClave123');
    fixture.detectChanges();

    expect(input.type).toBe('password');
    expect(icon.classList.contains('bi-eye')).toBeTrue();

    toggleBtn.click();
    fixture.detectChanges();

    expect(input.type).toBe('text');
    expect(icon.classList.contains('bi-eye-slash')).toBeTrue();
    expect(component.loginForm.get('password')?.value).toBe('MiClave123');

    toggleBtn.click();
    fixture.detectChanges();

    expect(input.type).toBe('password');
    expect(icon.classList.contains('bi-eye')).toBeTrue();
    expect(component.loginForm.get('password')?.value).toBe('MiClave123');
  });

  it('debe enlazar ¿Olvidaste tu contraseña? a /recuperar-contrasena', () => {
    const link: HTMLAnchorElement = fixture.nativeElement.querySelector('.forgot-password');
    expect(link.getAttribute('href')).toBe('/recuperar-contrasena');
  });
});
