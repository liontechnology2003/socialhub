import { Component, effect, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router, RouterLink } from '@angular/router';
import { catchError, forkJoin, of } from 'rxjs';
import { MyProfile } from '../../core/api.models';
import { AuthService } from '../../core/auth.service';
import { ProfileService } from '../../core/profile.service';
import { SocialGraphService } from '../../core/social-graph.service';
import { getAvatarTone, getInitials } from '../../shared/avatar-utils';
import { Icon } from '../../shared/icon';

interface HomeSummary {
  profile: MyProfile | null;
  friendsCount: number;
  followersCount: number;
  pendingCount: number;
}

@Component({
  selector: 'app-home',
  imports: [ReactiveFormsModule, RouterLink, Icon],
  templateUrl: './home.html',
  styleUrl: './home.scss',
})
export class Home {
  private readonly fb = inject(FormBuilder);
  private readonly router = inject(Router);
  protected readonly auth = inject(AuthService);
  private readonly profileService = inject(ProfileService);
  private readonly social = inject(SocialGraphService);

  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;

  protected readonly summary = signal<HomeSummary | null>(null);
  protected readonly loadingSummary = signal(false);

  protected readonly lookupForm = this.fb.nonNullable.group({
    userId: ['', [Validators.required]],
  });

  constructor() {
    effect(() => {
      if (this.auth.isAuthenticated()) {
        this.loadSummary();
      } else {
        this.summary.set(null);
      }
    });
  }

  protected openUserProfile(): void {
    const userId = this.lookupForm.controls.userId.value.trim();
    if (!userId) {
      this.lookupForm.markAllAsTouched();
      return;
    }
    void this.router.navigate(['/users', userId]);
  }

  private loadSummary(): void {
    this.loadingSummary.set(true);
    forkJoin({
      profile: this.profileService.getMyProfile().pipe(catchError(() => of(null))),
      friends: this.social.listFriends().pipe(catchError(() => of({ items: [] }))),
      followers: this.social.listFollowers().pipe(catchError(() => of({ items: [] }))),
      incoming: this.social
        .listFriendRequests('incoming', 'PENDING')
        .pipe(catchError(() => of({ items: [] }))),
      followRequests: this.social.listFollowRequests().pipe(catchError(() => of({ items: [] }))),
    }).subscribe({
      next: ({ profile, friends, followers, incoming, followRequests }) => {
        this.summary.set({
          profile,
          friendsCount: friends.items.length,
          followersCount: followers.items.length,
          pendingCount: incoming.items.length + followRequests.items.length,
        });
        this.loadingSummary.set(false);
      },
      error: () => {
        this.loadingSummary.set(false);
      },
    });
  }
}
