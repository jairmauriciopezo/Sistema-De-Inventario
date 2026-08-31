import { HttpErrorResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';

interface AsientoDemo {
  concepto: string;
  cantidad: number;
}

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule],
  templateUrl: './login.component.html',
  styleUrl: './login.component.scss',
})
export class LoginComponent implements OnInit {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly ruta = inject(ActivatedRoute);
  private readonly fb = inject(FormBuilder);

  /**
   * The signature of the screen: rule 1 drawn. Real movement types from the
   * backlog adding up to a balance, because the stock of a SKU is the sum of
   * its movements and never a number someone typed.
   */
  readonly asientos: AsientoDemo[] = [
    { concepto: 'Inventario inicial', cantidad: 12 },
    { concepto: 'Compra', cantidad: 6 },
    { concepto: 'Venta presencial', cantidad: -1 },
    { concepto: 'Venta Falabella', cantidad: -1 },
    { concepto: 'Merma', cantidad: -2 },
  ];

  readonly saldo = this.asientos.reduce((total, asiento) => total + asiento.cantidad, 0);

  readonly enviando = signal(false);
  readonly error = signal<string | null>(null);
  readonly expirada = signal(this.ruta.snapshot.queryParamMap.get('expirada') === '1');

  readonly formulario = this.fb.nonNullable.group({
    username: ['', Validators.required],
    password: ['', Validators.required],
  });

  ngOnInit(): void {
    // Asking who we are does two things: manda a quien ya tiene sesion directo
    // al panel en vez de pedirle credenciales de nuevo, y de paso deja puesta
    // la cookie XSRF-TOKEN que necesita el POST de login.
    this.auth.cargarSesion().subscribe({
      next: (usuario) => {
        if (usuario) {
          this.router.navigate(['/panel']);
        }
      },
      error: () => {
        // Sin sesion previa no hay nada que hacer aqui; el login lo dira.
      },
    });
  }

  entrar(): void {
    if (this.formulario.invalid || this.enviando()) {
      this.formulario.markAllAsTouched();
      return;
    }

    this.enviando.set(true);
    this.error.set(null);
    this.expirada.set(false);

    const { username, password } = this.formulario.getRawValue();

    this.auth.login(username, password).subscribe({
      next: () => this.router.navigate(['/panel']),
      error: (fallo: HttpErrorResponse) => {
        this.enviando.set(false);
        this.error.set(
          fallo.status === 401
            ? 'Usuario o contraseña incorrectos. Revísalos e intenta de nuevo.'
            : 'No se pudo conectar con el sistema. Intenta de nuevo en un momento.',
        );
      },
    });
  }

  signo(cantidad: number): string {
    return cantidad > 0 ? `+${cantidad}` : `${cantidad}`;
  }
}
