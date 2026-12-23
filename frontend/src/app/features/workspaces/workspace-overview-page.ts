import { DatePipe } from '@angular/common';
import { Component, computed, effect, inject, input, signal } from '@angular/core';
import { NonNullableFormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { Member, Workspace } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError } from '../../core/http/api-error';
import { WorkspaceService } from '../../core/workspaces/workspace.service';

/**
 * Shows the selected workspace and its members. Any member can view the list; the owner can add
 * an existing user by email and remove members. The server re-checks every role decision.
 */
@Component({
  selector: 'app-workspace-overview-page',
  imports: [ReactiveFormsModule, RouterLink, DatePipe],
  templateUrl: './workspace-overview-page.html',
  styleUrl: './workspace-overview-page.css',
})
export class WorkspaceOverviewPage {
  private readonly workspacesService = inject(WorkspaceService);
  private readonly auth = inject(AuthService);
  private readonly formBuilder = inject(NonNullableFormBuilder);

  readonly workspaceId = input.required<string>();

  protected readonly workspace = signal<Workspace | null>(null);
  protected readonly members = signal<Member[]>([]);
  protected readonly loading = signal(true);
  protected readonly loadError = signal<string | null>(null);
  protected readonly currentUserId = computed(() => this.auth.user()?.id ?? null);
  protected readonly canManage = computed(() => this.workspace()?.role === 'OWNER');

  protected readonly addForm = this.formBuilder.group({
    email: this.formBuilder.control('', [Validators.required, Validators.email]),
  });
  protected readonly adding = signal(false);
  protected readonly showAddErrors = signal(false);
  protected readonly addError = signal<string | null>(null);

  protected readonly pendingRemoval = signal<Member | null>(null);
  protected readonly removing = signal(false);
  protected readonly removeError = signal<string | null>(null);

  private loadSequence = 0;

  constructor() {
    effect(() => {
      const workspaceId = this.workspaceId();
      void this.load(workspaceId);
    });
  }

  protected async addMember(): Promise<void> {
    this.showAddErrors.set(true);
    if (this.addForm.invalid || this.adding()) {
      return;
    }
    this.adding.set(true);
    this.addError.set(null);
    try {
      const email = this.addForm.controls.email.value.trim();
      await firstValueFrom(this.workspacesService.addMember(this.workspaceId(), email));
      this.addForm.reset({ email: '' });
      this.showAddErrors.set(false);
      await this.reloadMembers();
    } catch (error) {
      this.addError.set(
        error instanceof ApiError ? error.message : 'Unable to add the member. Please try again.',
      );
    } finally {
      this.adding.set(false);
    }
  }

  protected askRemove(member: Member): void {
    this.removeError.set(null);
    this.pendingRemoval.set(member);
  }

  protected cancelRemove(): void {
    this.pendingRemoval.set(null);
    this.removeError.set(null);
  }

  protected async confirmRemove(): Promise<void> {
    const member = this.pendingRemoval();
    if (!member || this.removing()) {
      return;
    }
    this.removing.set(true);
    this.removeError.set(null);
    try {
      await firstValueFrom(this.workspacesService.removeMember(this.workspaceId(), member.userId));
      this.pendingRemoval.set(null);
      await this.reloadMembers();
    } catch (error) {
      this.removeError.set(
        error instanceof ApiError ? error.message : 'Unable to remove the member. Please try again.',
      );
    } finally {
      this.removing.set(false);
    }
  }

  private async load(workspaceId: string): Promise<void> {
    const sequence = ++this.loadSequence;
    this.loading.set(true);
    this.loadError.set(null);
    this.pendingRemoval.set(null);
    this.removeError.set(null);
    this.addError.set(null);
    try {
      const [workspace, members] = await Promise.all([
        firstValueFrom(this.workspacesService.get(workspaceId)),
        firstValueFrom(this.workspacesService.listMembers(workspaceId)),
      ]);
      if (sequence !== this.loadSequence) {
        return;
      }
      this.workspace.set(workspace);
      this.members.set(members);
    } catch (error) {
      if (sequence !== this.loadSequence) {
        return;
      }
      this.workspace.set(null);
      this.members.set([]);
      this.loadError.set(error instanceof ApiError ? error.message : 'Unable to load this workspace.');
    } finally {
      if (sequence === this.loadSequence) {
        this.loading.set(false);
      }
    }
  }

  private async reloadMembers(): Promise<void> {
    const sequence = this.loadSequence;
    const members = await firstValueFrom(this.workspacesService.listMembers(this.workspaceId()));
    if (sequence === this.loadSequence) {
      this.members.set(members);
    }
  }
}
