export type RolUsuario = 'OPERADOR' | 'CONSULTOR';

export interface Usuario {
  id: string;
  username: string;
  nombre: string;
  rol: RolUsuario;
}
