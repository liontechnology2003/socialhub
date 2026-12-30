import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import { Audience, MediaAsset } from '../../core/api.models';
import { MediaService } from '../../core/media.service';
import { StoryService } from '../../core/story.service';
import { Icon } from '../../shared/icon';

const ALLOWED_TYPES = new Set(['image/jpeg', 'image/png', 'image/gif']);

@Component({
  selector: 'app-story-create',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './story-create.html',
  styleUrl: './story-create.scss',
})
export class StoryCreatePage {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly mediaService = inject(MediaService);
  private readonly storyService = inject(StoryService);

  protected readonly previewUrl = signal<string | null>(null);
  protected readonly asset = signal<MediaAsset | null>(null);
  protected readonly uploading = signal(false);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    caption: ['', [Validators.maxLength(500)]],
    audience: ['FRIENDS' as Audience, [Validators.required]],
  });

  protected onFileSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0];
    input.value = '';
    if (!file) {
      return;
    }
    this.error.set(null);
    if (!ALLOWED_TYPES.has(file.type)) {
      this.error.set('Only JPEG, PNG and GIF images are supported.');
      return;
    }
    const previous = this.previewUrl();
    if (previous) {
      URL.revokeObjectURL(previous);
    }
    this.previewUrl.set(URL.createObjectURL(file));
    this.asset.set(null);
    this.uploading.set(true);

    this.mediaService.uploadImage(file).subscribe({
      next: (uploaded) => {
        this.uploading.set(false);
        this.asset.set(uploaded);
      },
      error: (err) => {
        this.uploading.set(false);
        this.error.set(apiErrorMessage(err, 'Story image upload failed.'));
      },
    });
  }

  protected submit(): void {
    const media = this.asset();
    if (!media || this.uploading() || this.submitting()) {
      return;
    }
    this.submitting.set(true);
    this.error.set(null);
    const raw = this.form.getRawValue();
    this.storyService
      .publish({
        mediaId: media.id,
        caption: raw.caption.trim() || null,
        audience: raw.audience,
      })
      .subscribe({
        next: () => {
          this.submitting.set(false);
          void this.router.navigate(['/']);
        },
        error: (err) => {
          this.submitting.set(false);
          this.error.set(apiErrorMessage(err, 'Could not publish story.'));
        },
      });
  }
}
