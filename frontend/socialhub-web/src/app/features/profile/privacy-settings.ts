import { DatePipe } from '@angular/common';
import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { AccountVisibility, MessagePermission } from '../../core/api.models';
import { ProfileService } from '../../core/profile.service';
import { Icon } from '../../shared/icon';

@Component({
  selector: 'app-privacy-settings',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './privacy-settings.html',
  styleUrl: './privacy-settings.scss',
})
export class PrivacySettingsPage {
  private readonly fb = inject(FormBuilder);
  private readonly profileService = inject(ProfileService);

  protected readonly loading = signal(true);
  protected readonly saving = signal(false);
  protected readonly error = signal<string | null>(null);
  protected readonly success = signal<string | null>(null);
  protected readonly updatedAt = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    accountVisibility: this.fb.nonNullable.control<AccountVisibility>('PUBLIC', Validators.required),
    messagePermission: this.fb.nonNullable.control<MessagePermission>('EVERYONE', Validators.required),
    showActivity: [true],
  });

  constructor() {
    this.profileService.getPrivacy().subscribe({
      next: (privacy) => {
        this.form.reset({
          accountVisibility: privacy.accountVisibility,
          messagePermission: privacy.messagePermission,
          showActivity: privacy.showActivity,
        });
        this.updatedAt.set(privacy.updatedAt);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'Unable to load your privacy settings.'));
        this.loading.set(false);
      },
    });
  }

  protected save(): void {
    if (this.form.invalid || this.saving()) {
      this.form.markAllAsTouched();
      return;
    }
    this.saving.set(true);
    this.error.set(null);
    this.success.set(null);
    this.profileService
      .updatePrivacy(this.form.getRawValue())
      .pipe(finalize(() => this.saving.set(false)))
      .subscribe({
        next: (privacy) => {
          this.form.reset({
            accountVisibility: privacy.accountVisibility,
            messagePermission: privacy.messagePermission,
            showActivity: privacy.showActivity,
          });
          this.updatedAt.set(privacy.updatedAt);
          this.success.set('Privacy settings saved.');
        },
        error: (err) => this.error.set(apiErrorMessage(err, 'Unable to save your privacy settings.')),
      });
  }
}
