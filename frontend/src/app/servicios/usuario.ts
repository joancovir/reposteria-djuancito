
import { Injectable } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable } from 'rxjs';
import { AuthResponseDTO } from '../modelos/authResponse';
import { Usuario } from '../modelos/usuario';
import { PasswordChangeDTO } from '../modelos/password-change-dto'; 
import { environment } from '../../../src/environments/environment'; 

@Injectable({
  providedIn: 'root'
})
export class UsuarioService {
  
private apiUrl = environment.apiUrl + '/usuarios'; 

  constructor(private http: HttpClient) { }

  registrar(usuario: any): Observable<any> {
    return this.http.post(`${this.apiUrl}/registro`, usuario);
  }

  login(credenciales: any): Observable<AuthResponseDTO> {
    return this.http.post<AuthResponseDTO>(`${this.apiUrl}/login`, credenciales);
  }

  obtenerMiPerfil(): Observable<Usuario> {
    return this.http.get<Usuario>(`${this.apiUrl}/mi-perfil`);
  }

  actualizarMiPerfil(usuario: Usuario): Observable<Usuario> {
    return this.http.put<Usuario>(`${this.apiUrl}/mi-perfil`, usuario);
  }

  cambiarPassword(passwordData: PasswordChangeDTO): Observable<any> {
    return this.http.post<any>(`${this.apiUrl}/cambiar-password`, passwordData);
  }

  solicitarRecuperacionPassword(email: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.apiUrl}/recuperar-password`, { email });
  }

  validarTokenRecuperacion(token: string): Observable<{ valid: boolean; message: string }> {
    return this.http.get<{ valid: boolean; message: string }>(`${this.apiUrl}/recuperar-password/validar`, {
      params: { token }
    });
  }

  restablecerPassword(token: string, nuevaPassword: string): Observable<{ message: string }> {
    return this.http.post<{ message: string }>(`${this.apiUrl}/restablecer-password`, {
      token,
      nuevaPassword
    });
  }
  obtenerTodosLosUsuarios(): Observable<Usuario[]> {
    return this.http.get<Usuario[]>(`${this.apiUrl}/todos`);
  }
  actualizarUsuarioPorAdmin(usuarioId: number, datos: any): Observable<Usuario> {
  return this.http.put<Usuario>(`${this.apiUrl}/${usuarioId}`, datos);
}
}


