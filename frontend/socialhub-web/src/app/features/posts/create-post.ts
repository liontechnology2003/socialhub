import { Component, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import { Audience, MediaAsset } from '../../core/api.models';
import { MediaService } from '../../core/media.service';
import { PostService } from '../../core/post.service';
import { Icon } from '../../shared/icon';

interface UploadedPreview {
  localId: string;
  fileName: string;
  previewUrl: string;
  status: 'uploading' | 'ready' | 'error';
  asset?: MediaAsset;
  error?: string;
}

const ALLOWED_TYPES = new Set(['image/jpeg', 'image/png', 'image/gif']);
const MAX_MEDIA = 4;

@Component({
  selector: 'app-create-post',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './create-post.html',
  styleUrl: './create-post.scss',
})
export class CreatePostPage {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  private readonly mediaService = inject(MediaService);
  private readonly postService = inject(PostService);

  protected readonly uploads = signal<UploadedPreview[]>([]);
  protected readonly submitting = signal(false);
  protected readonly error = signal<string | null>(null);

  protected readonly form = this.fb.nonNullable.group({
    body: ['', [Validators.maxLength(2000)]],
    audience: ['FRIENDS' as Audience, [Validators.required]],
    commentsEnabled: [true],
  });

  protected onFilesSelected(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    if (files.length === 0) {
      return;
    }
    this.error.set(null);

    const remainingSlots = MAX_MEDIA - this.uploads().length;
    if (remainingSlots <= 0) {
      this.error.set(`You can attach up to ${MAX_MEDIA} images per post.`);
      return;
    }

    for (const file of files.slice(0, remainingSlots)) {
      if (!ALLOWED_TYPES.has(file.type)) {
        this.error.set(`Unsupported image format "${file.name}". Only JPEG, PNG and GIF are allowed.`);
        continue;
      }
      const localId = `${Date.now()}-${Math.random().toString(16).slice(2)}`;
      const previewUrl = URL.createObjectURL(file);
      this.uploads.update((list) => [
        ...list,
        { localId, fileName: file.name, previewUrl, status: 'uploading' },
      ]);

      this.mediaService.uploadImage(file).subscribe({
        next: (asset) => {
          this.uploads.update((list) =>
            list.map((item) =>
              item.localId === localId ? { ...item, status: 'ready', asset } : item,
            ),
          );
        },
        error: (err) => {
          const message = apiErrorMessage(err, 'Image upload failed.');
          this.uploads.update((list) =>
            list.map((item) =>
              item.localId === localId ? { ...item, status: 'error', error: message } : item,
            ),
          );
        },
      });
    }
  }

  protected removeUpload(localId: string): void {
    const item = this.uploads().find((entry) => entry.localId === localId);
    if (item) {
      URL.revokeObjectURL(item.previewUrl);
    }
    this.uploads.update((list) => list.filter((entry) => entry.localId !== localId));
  }

  protected hasPendingUploads(): boolean {
    return this.uploads().some((item) => item.status === 'uploading');
  }

  protected submit(): void {
    if (this.submitting() || this.hasPendingUploads()) {
      return;
    }
    if (this.uploads().some((item) => item.status === 'error')) {
      this.error.set('Please remove failed uploads before publishing.');
      return;
    }
    const raw = this.form.getRawValue();
    const body = raw.body.trim();
    const mediaIds = this.uploads()
      .map((item) => item.asset?.id)
      .filter((id): id is string => Boolean(id));

    if (!body && mediaIds.length === 0) {
      this.error.set('Enter some text or attach at least one image.');
      return;
    }

    this.submitting.set(true);
    this.error.set(null);

    this.postService
      .createPost({
        body: body || null,
        audience: raw.audience,
        commentsEnabled: raw.commentsEnabled,
        mediaIds,
      })
      .subscribe({
        next: (post) => {
          this.submitting.set(false);
          void this.router.navigate(['/posts', post.id]);
        },
        error: (err) => {
          this.submitting.set(false);
          this.error.set(apiErrorMessage(err, 'Unable to publish post.'));
        },
      });
  }
}
