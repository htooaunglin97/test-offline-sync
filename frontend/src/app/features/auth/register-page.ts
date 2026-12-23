import { Component, inject, signal } from '@angular/core';
import {
  NonNullableFormBuilder,
  ReactiveFormsModule,
  ValidatorFn,
  Validators,
} from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { AuthService } from '../../core/auth/auth.service';
import { ApiError } from '../../core/http/api-error';

/** Group validator: the password confirmation must match the password. */
const passwordsMatch: ValidatorFn = (group) => {
  const password = group.get('password')?.value;
  const confirmation = group.get('confirmPassword')?.value;
  return password === confirmation ? null : { passwordMismatch: true };
};

@Component({
  selector: 'app-register-page',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './register-page.html',
})
export class RegisterPage {
  private readonly formBuilder = inject(NonNullableFormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  protected readonly form = this.formBuilder.group(
    {
      displayName: this.formBuilder.control('', [Validators.required, Validators.maxLength(100)]),
      email: this.formBuilder.control('', [Validators.required, Validators.email, Validators.maxLength(320)]),
      password: this.formBuilder.control('', [
        Validators.required,
        Validators.minLength(12),
        Validators.maxLength(128),
      ]),
      confirmPassword: this.formBuilder.control('', [Validators.required]),
    },
    { validators: passwordsMatch },
  );

  protected readonly submitting = signal(false);
  protected readonly showErrors = signal(false);
  protected readonly errorMessage = signal<string | null>(null);

  protected async submit(): Promise<void> {
    this.showErrors.set(true);
    if (this.form.invalid || this.submitting()) {
      return;
    }
    this.submitting.set(true);
    this.errorMessage.set(null);
    try {
      const { displayName, email, password } = this.form.getRawValue();
      await this.auth.register({ displayName, email, password });
      await this.router.navigateByUrl('/app');
    } catch (error) {
      if (error instanceof ApiError) {
        const fieldMessages = error.fieldErrors.map((fieldError) => fieldError.message).join(' ');
        this.errorMessage.set(fieldMessages ? `${error.message} ${fieldMessages}` : error.message);
      } else {
        this.errorMessage.set('Unable to create your account right now. Please try again.');
      }
    } finally {
      this.submitting.set(false);
    }
  }
}
