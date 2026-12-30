import { DatePipe } from '@angular/common';
import { Component, DestroyRef, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, Router, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import {
  Audience,
  CommentItem,
  PostItem,
  ReactionType,
  ReportResourceType,
} from '../../core/api.models';
import { PostService } from '../../core/post.service';
import { getAvatarTone, getInitials } from '../../shared/avatar-utils';
import { Icon } from '../../shared/icon';

const REACTION_OPTIONS: { type: ReactionType; label: string }[] = [
  { type: 'LIKE', label: 'Like' },
  { type: 'LOVE', label: 'Love' },
  { type: 'HAHA', label: 'Haha' },
  { type: 'WOW', label: 'Wow' },
  { type: 'SAD', label: 'Sad' },
  { type: 'ANGRY', label: 'Angry' },
];

@Component({
  selector: 'app-post-detail',
  imports: [DatePipe, ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './post-detail.html',
  styleUrl: './post-detail.scss',
})
export class PostDetailPage {
  private readonly route = inject(ActivatedRoute);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);
  private readonly fb = inject(FormBuilder);
  private readonly postService = inject(PostService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;
  protected readonly reactionOptions = REACTION_OPTIONS;

  protected readonly post = signal<PostItem | null>(null);
  protected readonly loading = signal(true);
  protected readonly error = signal<string | null>(null);
  protected readonly busy = signal(false);
  protected readonly feedback = signal<string | null>(null);
  protected readonly actionError = signal<string | null>(null);

  protected readonly editingPost = signal(false);
  protected readonly confirmDelete = signal(false);
  protected readonly showShare = signal(false);
  protected readonly reportTarget = signal<{ type: ReportResourceType; id: string } | null>(null);
  protected readonly editingCommentId = signal<string | null>(null);

  protected readonly editPostForm = this.fb.nonNullable.group({
    body: ['', [Validators.maxLength(2000)]],
    audience: ['PUBLIC' as Audience, [Validators.required]],
    commentsEnabled: [true],
  });

  protected readonly commentForm = this.fb.nonNullable.group({
    body: ['', [Validators.required, Validators.maxLength(1000)]],
  });

  protected readonly editCommentForm = this.fb.nonNullable.group({
    body: ['', [Validators.required, Validators.maxLength(1000)]],
  });

  protected readonly shareForm = this.fb.nonNullable.group({
    message: ['', [Validators.maxLength(500)]],
  });

  protected readonly reportForm = this.fb.nonNullable.group({
    reason: ['', [Validators.required, Validators.minLength(5), Validators.maxLength(500)]],
  });

  constructor() {
    this.route.paramMap.pipe(takeUntilDestroyed(this.destroyRef)).subscribe((params) => {
      const postId = params.get('postId');
      if (postId) {
        this.load(postId);
      }
    });
  }

  protected audienceLabel(audience: Audience): string {
    switch (audience) {
      case 'PUBLIC':
        return 'Public';
      case 'FRIENDS':
        return 'Friends';
      case 'FOLLOWERS':
        return 'Followers';
      case 'ONLY_ME':
        return 'Only me';
    }
  }

  protected toggleReaction(type: ReactionType): void {
    const current = this.post();
    if (!current || this.busy()) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    if (current.viewerReaction === type) {
      this.postService.removeReaction(current.id).subscribe({
        next: () => {
          this.busy.set(false);
          this.load(current.id);
        },
        error: (err) => this.handleActionError(err),
      });
      return;
    }
    this.postService.setReaction(current.id, type).subscribe({
      next: (res) => {
        this.busy.set(false);
        this.post.set({
          ...current,
          viewerReaction: res.reactionType,
          reactionCounts: res.reactionCounts,
          reactionCount: res.reactionCount,
        });
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected startEditPost(): void {
    const current = this.post();
    if (!current) {
      return;
    }
    this.editPostForm.setValue({
      body: current.body ?? '',
      audience: current.audience,
      commentsEnabled: current.commentsEnabled,
    });
    this.editingPost.set(true);
  }

  protected savePostEdit(): void {
    const current = this.post();
    if (!current || this.busy()) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    const val = this.editPostForm.getRawValue();
    this.postService
      .updatePost(current.id, {
        body: val.body.trim(),
        audience: val.audience,
        commentsEnabled: val.commentsEnabled,
      })
      .subscribe({
        next: (updated) => {
          this.busy.set(false);
          this.editingPost.set(false);
          this.post.set(updated);
          this.feedback.set('Post updated.');
        },
        error: (err) => this.handleActionError(err),
      });
  }

  protected deletePost(): void {
    const current = this.post();
    if (!current || this.busy()) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService.deletePost(current.id).subscribe({
      next: () => {
        this.busy.set(false);
        void this.router.navigate(['/profile']);
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected addComment(): void {
    const current = this.post();
    if (!current || this.busy() || this.commentForm.invalid) {
      this.commentForm.markAllAsTouched();
      return;
    }
    const body = this.commentForm.controls.body.value.trim();
    if (!body) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService.addComment(current.id, body).subscribe({
      next: (comment) => {
        this.busy.set(false);
        this.commentForm.reset({ body: '' });
        this.post.set({
          ...current,
          comments: [...current.comments, comment],
          commentCount: current.commentCount + 1,
        });
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected startEditComment(comment: CommentItem): void {
    this.editingCommentId.set(comment.id);
    this.editCommentForm.setValue({ body: comment.body });
  }

  protected saveCommentEdit(commentId: string): void {
    const current = this.post();
    if (!current || this.busy() || this.editCommentForm.invalid) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService.updateComment(commentId, this.editCommentForm.controls.body.value.trim()).subscribe({
      next: (updated) => {
        this.busy.set(false);
        this.editingCommentId.set(null);
        this.post.set({
          ...current,
          comments: current.comments.map((item) => (item.id === commentId ? updated : item)),
        });
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected deleteComment(commentId: string): void {
    const current = this.post();
    if (!current || this.busy()) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService.deleteComment(commentId).subscribe({
      next: () => {
        this.busy.set(false);
        this.post.set({
          ...current,
          comments: current.comments.filter((item) => item.id !== commentId),
          commentCount: Math.max(0, current.commentCount - 1),
        });
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected submitShare(): void {
    const current = this.post();
    if (!current || this.busy()) {
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService.sharePost(current.id, this.shareForm.controls.message.value.trim() || null).subscribe({
      next: () => {
        this.busy.set(false);
        this.showShare.set(false);
        this.shareForm.reset({ message: '' });
        this.post.set({ ...current, shareCount: current.shareCount + 1 });
        this.feedback.set('Post shared.');
      },
      error: (err) => this.handleActionError(err),
    });
  }

  protected openReport(type: ReportResourceType, id: string): void {
    this.reportTarget.set({ type, id });
    this.reportForm.reset({ reason: '' });
  }

  protected submitReport(): void {
    const target = this.reportTarget();
    if (!target || this.busy() || this.reportForm.invalid) {
      this.reportForm.markAllAsTouched();
      return;
    }
    this.clearMessages();
    this.busy.set(true);
    this.postService
      .report(target.type, target.id, this.reportForm.controls.reason.value.trim())
      .subscribe({
        next: () => {
          this.busy.set(false);
          this.reportTarget.set(null);
          this.feedback.set('Report submitted for moderation review.');
        },
        error: (err) => this.handleActionError(err),
      });
  }

  private load(postId: string): void {
    this.loading.set(true);
    this.error.set(null);
    this.postService.getPost(postId).subscribe({
      next: (post) => {
        this.post.set(post);
        this.loading.set(false);
      },
      error: (err) => {
        this.error.set(apiErrorMessage(err, 'This post could not be loaded or is unavailable.'));
        this.loading.set(false);
      },
    });
  }

  private clearMessages(): void {
    this.feedback.set(null);
    this.actionError.set(null);
  }

  private handleActionError(err: unknown): void {
    this.busy.set(false);
    this.actionError.set(apiErrorMessage(err, 'The action could not be completed.'));
  }
}
