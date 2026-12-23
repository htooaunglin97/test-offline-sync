import { ComponentFixture, TestBed } from '@angular/core/testing';
import { provideRouter, Router } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError } from '../../core/http/api-error';
import { RegisterPage } from './register-page';

const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('RegisterPage', () => {
  let fixture: ComponentFixture<RegisterPage>;
  let register: ReturnType<typeof vi.fn>;
  let navigateByUrl: ReturnType<typeof vi.spyOn>;

  beforeEach(async () => {
    register = vi.fn().mockResolvedValue(undefined);
    await TestBed.configureTestingModule({
      imports: [RegisterPage],
      providers: [provideRouter([]), { provide: AuthService, useValue: { register } }],
    }).compileComponents();

    navigateByUrl = vi
      .spyOn(TestBed.inject(Router), 'navigateByUrl')
      .mockResolvedValue(true);
    fixture = TestBed.createComponent(RegisterPage);
    fixture.detectChanges();
  });

  it('rejects a short password and a mismatched confirmation without calling the server', async () => {
    fill('Alice', 'alice@example.com', 'short', 'different');
    await submit();

    expect(register).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Use at least 12 characters for your password.');
    expect(fixture.nativeElement.textContent).toContain('Passwords do not match.');
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  it('registers a valid account and navigates to /app', async () => {
    fill('Alice', 'alice@example.com', 'correct-horse-battery-staple', 'correct-horse-battery-staple');
    await submit();

    expect(register).toHaveBeenCalledWith({
      displayName: 'Alice',
      email: 'alice@example.com',
      password: 'correct-horse-battery-staple',
    });
    expect(navigateByUrl).toHaveBeenCalledWith('/app');
  });

  it('shows the server message when registration is rejected', async () => {
    register.mockRejectedValue(
      new ApiError(409, 'EMAIL_ALREADY_REGISTERED', 'An account with this email address already exists.'),
    );
    fill('Alice', 'alice@example.com', 'correct-horse-battery-staple', 'correct-horse-battery-staple');
    await submit();

    const alert = fixture.nativeElement.querySelector('[role="alert"]') as HTMLElement | null;
    expect(alert?.textContent).toContain('An account with this email address already exists.');
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  function fill(displayName: string, email: string, password: string, confirmation: string): void {
    setInput('register-name', displayName);
    setInput('register-email', email);
    setInput('register-password', password);
    setInput('register-password-confirm', confirmation);
    fixture.detectChanges();
  }

  function setInput(id: string, value: string): void {
    const input = fixture.nativeElement.querySelector(`#${id}`) as HTMLInputElement;
    input.value = value;
    input.dispatchEvent(new Event('input'));
  }

  async function submit(): Promise<void> {
    const form = fixture.nativeElement.querySelector('form') as HTMLFormElement;
    form.dispatchEvent(new Event('submit'));
    fixture.detectChanges();
    await fixture.whenStable();
    await tick();
    fixture.detectChanges();
    await fixture.whenStable();
  }
});
