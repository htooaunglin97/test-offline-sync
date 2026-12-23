import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute, convertToParamMap, provideRouter, Router } from '@angular/router';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError } from '../../core/http/api-error';
import { LoginPage } from './login-page';

const tick = () => new Promise((resolve) => setTimeout(resolve, 0));

describe('LoginPage', () => {
  let fixture: ComponentFixture<LoginPage>;
  let login: ReturnType<typeof vi.fn>;
  let navigateByUrl: ReturnType<typeof vi.spyOn>;

  beforeEach(async () => {
    login = vi.fn().mockResolvedValue(undefined);
    await TestBed.configureTestingModule({
      imports: [LoginPage],
      providers: [
        provideRouter([]),
        { provide: AuthService, useValue: { login } },
        { provide: ActivatedRoute, useValue: { snapshot: { queryParamMap: convertToParamMap({}) } } },
      ],
    }).compileComponents();

    navigateByUrl = vi
      .spyOn(TestBed.inject(Router), 'navigateByUrl')
      .mockResolvedValue(true);
    fixture = TestBed.createComponent(LoginPage);
    fixture.detectChanges();
  });

  it('shows validation errors and does not call the service for an invalid form', async () => {
    await submit();

    expect(login).not.toHaveBeenCalled();
    expect(fixture.nativeElement.textContent).toContain('Enter a valid email address.');
    expect(fixture.nativeElement.textContent).toContain('Enter your password.');
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

  it('signs in and navigates to /app', async () => {
    setInput('login-email', 'alice@example.com');
    setInput('login-password', 'correct-horse-battery-staple');
    fixture.detectChanges();

    await submit();

    expect(login).toHaveBeenCalledWith({
      email: 'alice@example.com',
      password: 'correct-horse-battery-staple',
    });
    expect(navigateByUrl).toHaveBeenCalledWith('/app');
  });

  it('shows the server message when sign-in is rejected', async () => {
    login.mockRejectedValue(new ApiError(401, 'AUTH_INVALID_CREDENTIALS', 'Invalid email or password.'));
    setInput('login-email', 'alice@example.com');
    setInput('login-password', 'wrong-password');
    fixture.detectChanges();

    await submit();

    const alert = fixture.nativeElement.querySelector('[role="alert"]') as HTMLElement | null;
    expect(alert?.textContent).toContain('Invalid email or password.');
    expect(navigateByUrl).not.toHaveBeenCalled();
  });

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
