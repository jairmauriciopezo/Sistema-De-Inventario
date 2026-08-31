import { Component, inject } from '@angular/core';
import { Router } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';

/**
 * Landing screen after signing in. Deliberately bare: it exists so US-35 has
 * somewhere to arrive and somewhere to sign out from. The panel proper is
 * built story by story from US-04 onwards.
 */
@Component({
  selector: 'app-panel',
  standalone: true,
  templateUrl: './panel.component.html',
  styleUrl: './panel.component.scss',
})
export class PanelComponent {
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly usuario = this.auth.usuario;

  salir(): void {
    this.auth.logout().subscribe({
      // Whatever the backend answers, the session is over on this side.
      next: () => this.router.navigate(['/entrar']),
      error: () => this.router.navigate(['/entrar']),
    });
  }
}
