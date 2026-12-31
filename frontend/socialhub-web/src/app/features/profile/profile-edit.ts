import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, debounceTime, distinctUntilChanged, finalize, of, switchMap } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { ProfileService } from '../../core/profile.service';
import { getAvatarTone, getInitials } from '../../shared/avatar-utils';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'app-profile-edit',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './profile-edit.html',
  styleUrl: './profile-edit.scss',
})
export class ProfileEditPage {
  private readonly fb = inject(FormBuilder);
  private readonly profileService = inject(ProfileService);
  private readonly authService = inject(AuthService);
  protected readonly auth = inject(AuthService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);

  // Profile form (display name + bio)
  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(100)]],
    bio: ['', [Validators.maxLength(500)]],
  });

  // Username form
  protected readonly usernameForm = this.fb.nonNullable.group({
    username: ['', [Validators.required, Validators.minLength(3), Validators.maxLength(30), Validators.pattern('^[a-zA-Z0-9_]+$')]],
  });

  // Password form
  protected readonly passwordForm = this.fb.nonNullable.group({
    currentPassword: ['', [Validators.required]],
    newPassword: ['', [Validators.required, Validators.minLength(8), Validators.maxLength(128)]],
    confirmPassword: ['', [Validators.required]],
  });

  // Email form
  protected readonly emailForm = this.fb.nonNullable.group({
    currentPassword: ['', [Validators.required]],
    newEmail: ['', [Validators.required, Validators.email, Validators.maxLength(320)]],
    confirmEmail: ['', [Validators.required]],
  });

  protected readonly displayNameValue = toSignal(this.form.controls.displayName.valueChanges, {
    initialValue: '',
  });

  protected readonly bioValue = toSignal(this.form.controls.bio.valueChanges, {
    initialValue: '',
  });

  // Username availability check
  protected readonly usernameChecking = signal(false);
  protected readonly usernameAvailable = signal<boolean | null>(null);
  protected readonly usernameMessage = signal('');

  // Email availability check
  protected readonly emailChecking = signal(false);
  protected readonly emailAvailable = signal<boolean | null>(null);
  protected readonly emailMessage = signal('');

  protected readonly previewName = computed(() => {
    const raw = this.displayNameValue().trim();
    return raw || this.auth.currentUser()?.username || 'Your Name';
  });

  protected readonly previewBio = computed(() => this.bioValue().trim());

  constructor() {
    this.profileService.getMyProfile().subscribe({
      next: (profile) => {
        this.form.reset({ displayName: profile.displayName, bio: profile.bio ?? '' });
        this.usernameForm.reset({ username: profile.username ?? '' });
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'Unable to load your profile.'));
        this.loading.set(false);
      },
    });

    // Debounced username availability check
    this.usernameForm.controls.username.valueChanges.pipe(
      debounceTime(400),
      distinctUntilChanged(),
      switchMap((value) => {
        const v = value?.trim() ?? '';
        if (v.length < 3 || v.length > 30 || !/^[a-zA-Z0-9_]+$/.test(v)) {
          this.usernameAvailable.set(null);
          this.usernameMessage.set('');
          return of(null);
        }
        const current = this.auth.currentUser()?.username;
        if (v.toLowerCase() === current?.toLowerCase()) {
          this.usernameAvailable.set(null);
          this.usernameMessage.set('Current username');
          return of(null);
        }
        this.usernameChecking.set(true);
        this.usernameMessage.set('Checking…');
        return this.profileService.getPublicProfileByUsername(v).pipe(
          switchMap(() => of(false)),
          catchError(() => of(true)),
        );
      }),
    ).subscribe((available) => {
      this.usernameChecking.set(false);
      if (available === null) return;
      if (available) {
        this.usernameAvailable.set(true);
        this.usernameMessage.set('Username available');
      } else {
        this.usernameAvailable.set(false);
        this.usernameMessage.set('Username taken');
      }
    });

    // Debounced email availability check
    this.emailForm.controls.newEmail.valueChanges.pipe(
      debounceTime(400),
      distinctUntilChanged(),
      switchMap((value) => {
        const v = value?.trim() ?? '';
        if (v.length === 0 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v)) {
          this.emailAvailable.set(null);
          this.emailMessage.set('');
          return of(null);
        }
        const current = this.auth.currentUser()?.email;
        if (v.toLowerCase() === current?.toLowerCase()) {
          this.emailAvailable.set(null);
          this.emailMessage.set('Current email');
          return of(null);
        }
        this.emailChecking.set(true);
        this.emailMessage.set('Checking…');
        return this.profileService.getPublicProfileByUsername(v).pipe(
          switchMap(() => of(false)),
          catchError(() => of(true)),
        );
      }),
    ).subscribe((available) => {
      this.emailChecking.set(false);
      if (available === null) return;
      if (available) {
        this.emailAvailable.set(true);
        this.emailMessage.set('Email available');
      } else {
        this.emailAvailable.set(false);
        this.emailMessage.set('Email already in use');
      }
    });
  }

  protected saveProfile(): void {
    if (this.saving()) return;
    const raw = this.form.getRawValue();
    const displayName = raw.displayName.trim();
    if (displayName.length === 0) {
      this.form.controls.displayName.setErrors({ required: true });
    }
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    this.profileService
      .updateMyProfile({ displayName, bio: raw.bio.trim() })
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (profile) => {
          this.form.reset({ displayName: profile.displayName, bio: profile.bio ?? '' });
          this.success.set('Profile changes saved.');
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to save your profile.')),
      });
  }

  protected saveUsername(): void {
    if (this.saving()) return;
    const raw = this.usernameForm.getRawValue();
    const username = raw.username.trim();
    if (username.length === 0) {
      this.usernameForm.controls.username.setErrors({ required: true });
    }
    if (this.usernameForm.invalid) {
      this.usernameForm.markAllAsTouched();
      return;
    }
    if (this.usernameAvailable() === false) {
      this.error.set('Username is not available.');
      return;
    }
    const current = this.auth.currentUser()?.username;
    if (username.toLowerCase() === current?.toLowerCase()) {
      this.error.set('This is already your username.');
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    this.profileService
      .changeUsername(username)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (profile) => {
          this.usernameForm.reset({ username: profile.username });
          this.usernameAvailable.set(null);
          this.usernameMessage.set('');
          this.success.set('Username updated. Your new handle is @' + profile.username);
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to update username.')),
      });
  }

  protected savePassword(): void {
    if (this.saving()) return;
    const raw = this.passwordForm.getRawValue();
    if (raw.newPassword !== raw.confirmPassword) {
      this.passwordForm.controls.confirmPassword.setErrors({ mismatch: true });
    }
    if (this.passwordForm.invalid) {
      this.passwordForm.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    this.profileService
      .changePassword(raw.currentPassword, raw.newPassword)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (response) => {
          this.passwordForm.reset({ currentPassword: '', newPassword: '', confirmPassword: '' });
          this.authService.setSessionPublic(response);
          this.success.set('Password updated. You have been logged in with the new password.');
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to update password.')),
      });
  }

  protected saveEmail(): void {
    if (this.saving()) return;
    const raw = this.emailForm.getRawValue();
    if (raw.newEmail !== raw.confirmEmail) {
      this.emailForm.controls.confirmEmail.setErrors({ mismatch: true });
    }
    if (this.emailForm.invalid) {
      this.emailForm.markAllAsTouched();
      return;
    }
    if (this.emailAvailable() === false) {
      this.error.set('Email is already in use.');
      return;
    }
    const current = this.auth.currentUser()?.email;
    if (raw.newEmail.toLowerCase() === current?.toLowerCase()) {
      this.error.set('This is already your email.');
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    this.profileService
      .changeEmail(raw.currentPassword, raw.newEmail)
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (profile) => {
          this.emailForm.reset({ currentPassword: '', newEmail: '', confirmEmail: '' });
          this.emailAvailable.set(null);
          this.emailMessage.set('');
          this.authService.setUser({ ...profile, id: profile.userId, status: 'ACTIVE', createdAt: '', email: profile.email });
          this.success.set('Email updated to ' + profile.email);
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to update email.')),
      });
  }
}