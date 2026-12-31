import { Component, inject } from '@angular/core';
import { RouterLink, RouterLinkActive, RouterOutlet } from '@angular/router';
import { AuthService } from './core/auth.service';
import { MessagingInboxService } from './core/messaging-inbox.service';
import { getAvatarTone, getInitials } from './shared/avatar-utils';
import { Icon } from './shared/icon';

@Component({
  imports: [RouterLink, RouterLinkActive, RouterOutlet, Icon],
  selector: 'app-root',
  styleUrl: './app.scss',
  templateUrl: './app.html',
})
export class App {
  protected readonly auth = inject(AuthService);
  protected readonly inbox = inject(MessagingInboxService);
  protected readonly initials = getInitials;
  protected readonly avatarTone = getAvatarTone;
}
