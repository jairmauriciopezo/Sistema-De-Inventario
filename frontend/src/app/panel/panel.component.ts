import { Component, inject } from '@angular/core';
import { Router, RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from '../core/auth/auth.service';

/**
 * The signed-in shell: identity, sign out, and the navigation that grows one
 * story at a time. Its children are the actual screens.
 */
@Component({
  selector: 'app-panel',
  standalone: true,
  imports: [RouterOutlet, RouterLink, RouterLinkActive],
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
