import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter } from '@angular/router';
import { of } from 'rxjs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Member, User, Workspace } from '../../core/auth/auth.models';
import { AuthService } from '../../core/auth/auth.service';
import { WorkspaceService } from '../../core/workspaces/workspace.service';
import { WorkspaceOverviewPage } from './workspace-overview-page';

const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

const owner: User = { id: 'u1', email: 'owner@example.com', displayName: 'Owner' };
const bob: User = { id: 'u2', email: 'bob@example.com', displayName: 'Bob' };

const ownerMember: Member = {
  userId: 'u1',
  email: 'owner@example.com',
  displayName: 'Owner',
  role: 'OWNER',
  joinedAt: '2026-01-01T00:00:00Z',
};
const bobMember: Member = {
  userId: 'u2',
  email: 'bob@example.com',
  displayName: 'Bob',
  role: 'MEMBER',
  joinedAt: '2026-01-02T00:00:00Z',
};

function workspace(role: 'OWNER' | 'MEMBER'): Workspace {
  return {
    id: 'w1',
    name: 'Field Ops',
    ownerUserId: 'u1',
    role,
    createdAt: '2026-01-01T00:00:00Z',
    updatedAt: '2026-01-01T00:00:00Z',
  };
}

describe('WorkspaceOverviewPage', () => {
  let workspaceService: {
    get: ReturnType<typeof vi.fn>;
    listMembers: ReturnType<typeof vi.fn>;
    addMember: ReturnType<typeof vi.fn>;
    removeMember: ReturnType<typeof vi.fn>;
  };
  let fixture: ComponentFixture<WorkspaceOverviewPage>;

  beforeEach(() => {
    workspaceService = {
      get: vi.fn(),
      listMembers: vi.fn(),
      addMember: vi.fn(),
      removeMember: vi.fn(),
    };
  });

  afterEach(() => {
    fixture?.destroy();
  });

  async function createPage(user: User, role: 'OWNER' | 'MEMBER'): Promise<void> {
    await TestBed.configureTestingModule({
      imports: [WorkspaceOverviewPage],
      providers: [
        provideRouter([]),
        { provide: WorkspaceService, useValue: workspaceService },
        { provide: AuthService, useValue: { user: signal(user) } },
      ],
    }).compileComponents();

    workspaceService.get.mockReturnValue(of(workspace(role)));
    workspaceService.listMembers.mockReturnValue(of([ownerMember, bobMember]));
    fixture = TestBed.createComponent(WorkspaceOverviewPage);
    fixture.componentRef.setInput('workspaceId', 'w1');
    fixture.detectChanges();
    await fixture.whenStable();
    await tick();
    fixture.detectChanges();
    await fixture.whenStable();
  }

  it('shows workspace details and member management controls to the owner', async () => {
    await createPage(owner, 'OWNER');

    const element = fixture.nativeElement as HTMLElement;
    expect(workspaceService.get).toHaveBeenCalledWith('w1');
    expect(workspaceService.listMembers).toHaveBeenCalledWith('w1');
    expect(element.querySelector('h1')?.textContent).toContain('Field Ops');
    expect(element.textContent).toContain('bob@example.com');
    expect(element.querySelector('#member-email')).not.toBeNull();
    expect(removeButtons(element)).toHaveLength(1);
  });

  it('hides member management from regular members', async () => {
    await createPage(bob, 'MEMBER');

    const element = fixture.nativeElement as HTMLElement;
    expect(element.querySelector('h1')?.textContent).toContain('Field Ops');
    expect(element.querySelector('#member-email')).toBeNull();
    expect(element.textContent).toContain('Only the workspace owner can add or remove members.');
    expect(removeButtons(element)).toHaveLength(0);
  });

  it('asks for confirmation and removes a member after the owner confirms', async () => {
    await createPage(owner, 'OWNER');

    workspaceService.removeMember.mockReturnValue(of(undefined));
    workspaceService.listMembers.mockReturnValue(of([ownerMember]));

    clickButton(fixture.nativeElement as HTMLElement, 'Remove');
    fixture.detectChanges();

    const confirmGroup = (fixture.nativeElement as HTMLElement).querySelector('.confirm-remove');
    expect(confirmGroup?.textContent).toContain('Cancel');
    expect(workspaceService.removeMember).not.toHaveBeenCalled();

    (confirmGroup?.querySelector('button') as HTMLButtonElement).click();
    fixture.detectChanges();
    await fixture.whenStable();
    await tick();
    fixture.detectChanges();
    await fixture.whenStable();

    expect(workspaceService.removeMember).toHaveBeenCalledWith('w1', 'u2');
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('bob@example.com');
  });
});

function removeButtons(element: HTMLElement): HTMLButtonElement[] {
  return Array.from(element.querySelectorAll('button')).filter(
    (button) => button.textContent?.trim() === 'Remove',
  );
}

function clickButton(element: HTMLElement, label: string): void {
  const button = Array.from(element.querySelectorAll('button')).find(
    (candidate) => candidate.textContent?.trim() === label,
  );
  if (!button) {
    throw new Error(`Button "${label}" was not found`);
  }
  button.click();
}
