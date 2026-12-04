import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { provideHttpClient } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';

import { RegistroComponent } from './registro';

describe('RegistroComponent', () => {
  let component: RegistroComponent;
  let fixture: ComponentFixture<RegistroComponent>;

  beforeEach(async () => {
    await TestBed.configureTestingModule({
      imports: [RegistroComponent],
      providers: [provideRouter([]), provideHttpClient(), provideHttpClientTesting()]
    }).compileComponents();

    fixture = TestBed.createComponent(RegistroComponent);
    component = fixture.componentInstance;
    fixture.detectChanges();
  });

  it('should create', () => {
    expect(component).toBeTruthy();
  });

  it('debe alternar visibilidad de contraseña en registro sin perder lo escrito', () => {
    const input: HTMLInputElement = fixture.nativeElement.querySelector('#password');
    const toggleBtn: HTMLButtonElement = fixture.nativeElement.querySelector('.btn-toggle-password');

    component.registroForm.get('password')?.setValue('Secreta99');
    fixture.detectChanges();

    expect(input.type).toBe('password');
    toggleBtn.click();
    fixture.detectChanges();

    expect(input.type).toBe('text');
    expect(component.registroForm.get('password')?.value).toBe('Secreta99');
  });
});
