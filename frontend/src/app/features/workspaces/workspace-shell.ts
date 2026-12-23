import { Component, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterOutlet } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError } from '../../core/http/api-error';
import { WorkspaceService } from '../../core/workspaces/workspace.service';

/**
 * Workspace context shell for /w/:workspaceId routes: workspace switcher, create-workspace form,
 * account controls, and a router outlet for the active workspace page.
 */
@Component({
  selector: 'app-workspace-shell',
  imports: [ReactiveFormsModule, RouterOutlet],
  templateUrl: './workspace-shell.html',
  styleUrl: './workspace-shell.css',
})
export class WorkspaceShell {
  private readonly auth = inject(AuthService);
  private readonly workspacesService = inject(WorkspaceService);
  private readonly router = inject(Router);
  private readonly formBuilder = inject(NonNullableFormBuilder);

  readonly workspaceId = input.required<string>();

  protected readonly workspaces = this.auth.workspaces;
  protected readonly currentUser = this.auth.user;

  protected readonly createOpen = signal(false);
  protected readonly creating = signal(false);
  protected readonly createError = signal<string | null>(null);
  protected readonly showCreateErrors = signal(false);
  protected readonly createForm = this.formBuilder.group({
    name: this.formBuilder.control('', [Validators.required, Validators.maxLength(120)]),
  });

  protected switchWorkspace(event: Event): void {
    const workspaceId = (event.target as HTMLSelectElement).value;
    if (workspaceId && workspaceId !== this.workspaceId()) {
      void this.router.navigate(['/w', workspaceId, 'overview']);
    }
  }

  protected toggleCreate(): void {
    this.createOpen.update((open) => !open);
    this.createError.set(null);
    this.showCreateErrors.set(false);
  }

  protected async createWorkspace(): Promise<void> {
    this.showCreateErrors.set(true);
    if (this.createForm.invalid || this.creating()) {
      return;
    }
    this.creating.set(true);
    this.createError.set(null);
    try {
      const name = this.createForm.controls.name.value.trim();
      const workspace = await firstValueFrom(this.workspacesService.create(name));
      await this.auth.loadWorkspaces();
      this.createForm.reset({ name: '' });
      this.createOpen.set(false);
      this.showCreateErrors.set(false);
      await this.router.navigate(['/w', workspace.id, 'overview']);
    } catch (error) {
      this.createError.set(
        error instanceof ApiError ? error.message : 'Unable to create the workspace. Please try again.',
      );
    } finally {
      this.creating.set(false);
    }
  }

  protected async logout(): Promise<void> {
    await this.auth.logout();
    await this.router.navigate(['/login'], { replaceUrl: true });
  }
}
