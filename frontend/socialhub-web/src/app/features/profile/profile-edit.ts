import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { ProfileService } from '../../core/profile.service';

@Component({
  selector: 'app-profile-edit',
  imports: [ReactiveFormsModule, RouterLink],
  templateUrl: './profile-edit.html',
  styleUrl: './profile-edit.scss',
})
export class ProfileEditPage {
  private readonly fb = inject(FormBuilder);
  private readonly profileService = inject(ProfileService);

  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    displayName: ['', [Validators.required, Validators.maxLength(100)]],
    bio: ['', [Validators.maxLength(500)]],
  });

  constructor() {
    this.profileService.getMyProfile().subscribe({
      next: (profile) => {
        this.form.patchValue({ displayName: profile.displayName, bio: profile.bio ?? '' });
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
          this.form.patchValue({ displayName: profile.displayName, bio: profile.bio ?? '' });
          this.success.set('Profile saved.');
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to save your profile.')),
      });
  }
}
