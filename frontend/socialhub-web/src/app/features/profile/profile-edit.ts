import { Component, computed, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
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
  protected readonly auth = inject(AuthService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(100)]],
    bio: ['', [Validators.maxLength(500)]],
  });

  protected readonly displayNameValue = toSignal(this.form.controls.displayName.valueChanges, {
    initialValue: '',
  });

  protected readonly bioValue = toSignal(this.form.controls.bio.valueChanges, {
    initialValue: '',
  });

  protected readonly previewName = computed(() => {
    const raw = this.displayNameValue().trim();
    return raw || this.auth.currentUser()?.username || 'Your Name';
  });

  protected readonly previewBio = computed(() => this.bioValue().trim());

  constructor() {
    this.profileService.getMyProfile().subscribe({
      next: (profile) => {
        this.form.reset({ displayName: profile.displayName, bio: profile.bio ?? '' });
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'Unable to load your profile.'));
        this.loading.set(false);
      },
    });
  }

  protected save(): void {
    if (this.saving()) {
      return;
    }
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
}
