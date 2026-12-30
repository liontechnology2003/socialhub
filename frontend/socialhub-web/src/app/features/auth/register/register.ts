import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { apiErrorMessage } from '../../../core/api-error';
import { AuthService } from '../../../core/auth.service';
import { Icon } from '../../../shared/icon';

export const USERNAME_PATTERN = /^[A-Za-z0-9._]{3,30}$/;
export const PASSWORD_PATTERN = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{12,72}$/;

interface PasswordRule {
  label: string;
  met: boolean;
}

@Component({
  selector: 'app-register',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './register.html',
  styleUrl: './register.scss',
})
export class RegisterPage {
  private readonly fb = inject(FormBuilder);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  readonly submitting = signal(false);
  readonly error = signal<string | null>(null);
  readonly showPassword = signal(false);

  readonly form = this.fb.nonNullable.group({
    email: ['', [Validators.required, Validators.email, Validators.maxLength(320)]],
    username: ['', [Validators.required, Validators.pattern(USERNAME_PATTERN)]],
    password: ['', [Validators.required, Validators.pattern(PASSWORD_PATTERN)]],
  });

  private readonly passwordValue = toSignal(this.form.controls.password.valueChanges, {
    initialValue: '',
  });

  readonly passwordRules = computed<ReadonlyArray<PasswordRule>>(() => {
    const value = this.passwordValue();
    return [
      { label: '12–72 characters', met: value.length >= 12 && value.length <= 72 },
      { label: 'Uppercase letter', met: /[A-Z]/.test(value) },
      { label: 'Lowercase letter', met: /[a-z]/.test(value) },
      { label: 'Number', met: /\d/.test(value) },
      { label: 'Symbol (!@#$…)', met: /[^A-Za-z0-9]/.test(value) },
    ];
  });

  readonly passwordScore = computed(() => this.passwordRules().filter((rule) => rule.met).length);

  togglePasswordVisibility(): void {
    this.showPassword.update((visible) => !visible);
  }

  submit(): void {
    if (this.form.invalid || this.submitting()) {
      this.form.markAllAsTouched();
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    this.auth
      .register(this.form.getRawValue())
      .pipe(finalize(() => this.submitting.set(false)))
      .subscribe({
        next: () => void this.router.navigate(['/login'], { queryParams: { registered: '1' } }),
        error: (err) => this.error.set(apiErrorMessage(err, 'Registration failed. Please check your details.')),
      });
  }
}
