import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { Meta, Title } from '@angular/platform-browser';

type PageId = 'about' | 'help' | 'press' | 'api' | 'jobs' | 'privacy' | 'terms';

interface PageData {
  title: string;
  description: string;
  sections: Section[];
}

interface Section {
  heading: string;
  html: string;
}

const PAGES: Record<PageId, PageData> = {
  about: {
    title: 'About · MindConnect',
    description: 'Learn about MindConnect — a privacy-first social network.',
    sections: [
      {
        heading: 'Our mission',
        html: `
          <p>MindConnect is a hybrid social network that combines the best of Instagram-style following,
          posts, and stories with Facebook-style friendships, groups, and messaging — all built on a
          foundation of granular privacy controls.</p>
          <p>We believe you should decide who sees your content, who can message you, and how your
          data is used. Every feature is designed with consent and control as defaults.</p>
        `
      },
      {
        heading: 'What makes us different',
        html: `
          <ul>
            <li><strong>Privacy by design:</strong> Accounts default to private. You choose exactly who sees each post, story, and profile detail.</li>
            <li><strong>Two relationship models:</strong> Follow public creators, or send friend requests for mutual connections — you decide the vibe.</li>
            <li><strong>Groups & messaging:</strong> Private groups with roles, end-to-end encrypted direct messages, and rich media support.</li>
            <li><strong>No algorithmic feed:</strong> Chronological home feed from people you follow and your friends. No hidden ranking.</li>
            <li><strong>Open APIs:</strong> Build your own clients, bots, and integrations with our documented REST and WebSocket APIs.</li>
          </ul>
        `
      },
      {
        heading: 'Technology',
        html: `
          <p>MindConnect runs on a microservices architecture (Spring Boot, Angular, PostgreSQL, RabbitMQ, MinIO).
          The frontend is a progressive Angular 22 SPA; the backend exposes versioned REST endpoints and STOMP
          WebSocket streams. All services are independently deployable and own their data.</p>
        `
      }
    ]
  },
  help: {
    title: 'Help · MindConnect',
    description: 'Find answers to common questions about using MindConnect.',
    sections: [
      {
        heading: 'Getting started',
        html: `
          <p><strong>How do I create an account?</strong> Click <a routerLink="/register">Create account</a>, enter your email, choose a username and password. You’ll be signed in automatically.</p>
          <p><strong>I forgot my password.</strong> On the sign-in page, click “Forgot password?” and follow the reset link sent to your email.</p>
          <p><strong>Can I change my username?</strong> Yes — go to <a routerLink="/profile/edit">Edit profile</a> and update your username (must be unique).</p>
        `
      },
      {
        heading: 'Privacy & visibility',
        html: `
          <p><strong>What does “Private account” mean?</strong> Only approved followers can see your posts, stories, bio, avatar, and cover. Non-followers see only your username.</p>
          <p><strong>How do I control who sees a specific post?</strong> When creating a post, choose the audience: Public, Friends, Followers, or Only me. You can also edit the audience later.</p>
          <p><strong>Can I block someone?</strong> Yes. Visit their profile, open the menu, and choose “Block”. They won’t be able to find you, see your content, or message you.</p>
        `
      },
      {
        heading: 'Messaging & groups',
        html: `
          <p><strong>Who can message me?</strong> Set this in <a routerLink="/profile/privacy">Privacy settings</a>: Everyone, Friends, Followers, or No one.</p>
          <p><strong>How do I create a group?</strong> Go to the Groups section and click “Create group”. Choose Public (anyone can join) or Private (invite/approval required).</p>
          <p><strong>Are messages encrypted?</strong> Direct messages use end-to-end encryption; group messages are encrypted in transit and at rest.</p>
        `
      },
      {
        heading: 'Troubleshooting',
        html: `
          <p><strong>The app feels slow.</strong> Hard-refresh (Ctrl+Shift+R). If it persists, check your connection or try a different browser.</p>
          <p><strong>I’m not getting notifications.</strong> Ensure browser notifications are allowed for this site and check <a routerLink="/profile/privacy">Privacy settings → Show activity</a>.</p>
          <p><strong>Something looks broken.</strong> Open an issue on our <a href="https://github.com/liontechnology2003/socialhub/issues" target="_blank" rel="noopener">GitHub</a> with steps to reproduce.</p>
        `
      }
    ]
  },
  press: {
    title: 'Press · MindConnect',
    description: 'Press kit, brand assets, and media contacts for MindConnect.',
    sections: [
      {
        heading: 'Brand assets',
        html: `
          <p>Download the official MindConnect logo and mark in SVG and PNG formats.</p>
          <ul>
            <li><a href="/mindconnect-logo.svg" target="_blank" rel="noopener">Full logo (SVG)</a> — mark + wordmark</li>
            <li><a href="/mindconnect-mark.svg" target="_blank" rel="noopener">Mark only (SVG)</a> — icon for avatars, favicons, app icons</li>
            <li><a href="/apple-touch-icon.png" target="_blank" rel="noopener">Apple touch icon (180×180 PNG)</a></li>
          </ul>
          <p>Please do not stretch, recolor, or modify the assets. Use the indigo <code>#4f46e5</code> on light backgrounds; white on dark.</p>
        `
      },
      {
        heading: 'Logos & usage',
        html: `
          <p>The mark is a stylized “M” formed by two connecting paths, symbolizing minds connecting.
          The wordmark uses the system font stack at 800 weight, –0.035em tracking.</p>
          <p>Minimum clear space: half the mark height on all sides. Minimum display width: 24 px (mark) / 120 px (full logo).</p>
        `
      },
      {
        heading: 'Media contact',
        html: `
          <p>For press inquiries, interviews, or partnership requests, email <a href="mailto:press@mindconnect.example">press@mindconnect.example</a>.</p>
        `
      }
    ]
  },
  api: {
    title: 'API · MindConnect',
    description: 'Overview of the MindConnect REST and WebSocket APIs.',
    sections: [
      {
        heading: 'Base URL',
        html: `
          <p><code>https://api.mindconnect.example/api/v1</code> (production)<br>
          <code>http://localhost:8080/api/v1</code> (local dev via API Gateway)</p>
        `
      },
      {
        heading: 'Authentication',
        html: `
          <p>All authenticated endpoints require a short-lived JWT access token in the <code>Authorization: Bearer &lt;token&gt;</code> header.
          Obtain tokens via <code>POST /api/v1/auth/login</code> (returns access token + sets HttpOnly refresh cookie).
          Rotate with <code>POST /api/v1/auth/refresh</code>. Logout revokes the refresh token: <code>POST /api/v1/auth/logout</code>.</p>
        `
      },
      {
        heading: 'Core services',
        html: `
          <table>
            <thead><tr><th>Service</th><th>Prefix</th><th>Key endpoints</th></tr></thead>
            <tbody>
              <tr><td>Auth</td><td><code>/auth</code></td><td>register, login, refresh, logout, me</td></tr>
              <tr><td>Profile</td><td><code>/me/profile</code>, <code>/users/:id</code></td><td>get/update profile, privacy settings, search users</td></tr>
              <tr><td>Social Graph</td><td><code>/users/:id/friend-requests</code>, <code>/follow</code>, <code>/block</code></td><td>friends, followers, follow requests, blocks</td></tr>
              <tr><td>Content</td><td><code>/posts</code>, <code>/comments</code></td><td>create, search, reactions, shares, media</td></tr>
              <tr><td>Feed</td><td><code>/feed</code></td><td>home feed, cursor pagination</td></tr>
              <tr><td>Stories</td><td><code>/stories</code></td><td>create, view, replies</td></tr>
              <tr><td>Messaging</td><td><code>/conversations</code>, <code>/ws/messages</code></td><td>DMs, groups, STOMP WebSocket</td></tr>
              <tr><td>Notifications</td><td><code>/notifications</code>, <code>/ws/notifications</code></td><td>list, mark read, WebSocket stream</td></tr>
              <tr><td>Groups</td><td><code>/groups</code></td><td>create, join, members, roles</td></tr>
              <tr><td>Media</td><td><code>/media</code></td><td>upload, signed URLs, processing status</td></tr>
            </tbody>
          </table>
        `
      },
      {
        heading: 'WebSocket (STOMP)',
        html: `
          <p>Connect to <code>wss://api.mindconnect.example/ws/messages</code> or <code>/ws/notifications</code>
          with the JWT in the <code>Authorization</code> header (or cookie). Subscribe to <code>/user/queue/messages</code>
          and <code>/user/queue/notifications</code> for real-time delivery.</p>
        `
      },
      {
        heading: 'Rate limits & errors',
        html: `
          <p>Default: 120 requests/min per IP for auth, 300/min for authenticated API. Responses use a standard error envelope:
          <code>{ "code": "ERROR_CODE", "message": "...", "details": {} }</code> with appropriate HTTP status.</p>
        `
      },
      {
        heading: 'OpenAPI spec',
        html: `
          <p>Download the full OpenAPI 3.1 document: <a href="/openapi.json" target="_blank" rel="noopener">openapi.json</a>
          (generated from SpringDoc annotations).</p>
        `
      }
    ]
  },
  jobs: {
    title: 'Jobs · MindConnect',
    description: 'Join the team building MindConnect.',
    sections: [
      {
        heading: 'Open positions',
        html: `
          <p>We’re a small, distributed team. Current openings:</p>
          <ul>
            <li><strong>Backend Engineer (Spring Boot)</strong> — design services, optimize Postgres, own features end-to-end.</li>
            <li><strong>Frontend Engineer (Angular)</strong> — build accessible, performant SPA features; design system work.</li>
            <li><strong>DevOps / Platform</strong> — CI/CD, observability, infra as code, cost optimization.</li>
          </ul>
          <p>All roles are remote-first with flexible hours. We value clear writing, autonomy, and a bias for shipping.</p>
        `
      },
      {
        heading: 'How to apply',
        html: `
          <p>Email <a href="mailto:jobs@mindconnect.example">jobs@mindconnect.example</a> with:</p>
          <ul>
            <li>Your resume or LinkedIn/GitHub profile</li>
            <li>A short note on why MindConnect interests you</li>
            <li>Links to 1–2 things you’ve built (code, writing, design, etc.)</li>
          </ul>
          <p>We reply to every application within a week.</p>
        `
      },
      {
        heading: 'Internships',
        html: `
          <p>We occasionally offer 3–6 month paid internships for students and career-changers.
          Announcements go out on our <a href="https://github.com/liontechnology2003/socialhub" target="_blank" rel="noopener">GitHub</a> and mailing list.</p>
        `
      }
    ]
  },
  privacy: {
    title: 'Privacy Policy · MindConnect',
    description: 'How MindConnect collects, uses, and protects your data.',
    sections: [
      {
        heading: 'Data we collect',
        html: `
          <ul>
            <li><strong>Account data:</strong> email, username, password hash, display name, bio, avatar, cover image.</li>
            <li><strong>Content:</strong> posts, comments, reactions, stories, messages, media uploads.</li>
            <li><strong>Social graph:</strong> friend requests, follow relationships, blocks, group memberships.</li>
            <li><strong>Usage & logs:</strong> IP address, user agent, request timestamps, error logs (retained ≤ 30 days).</li>
          </ul>
        `
      },
      {
        heading: 'How we use it',
        html: `
          <ul>
            <li>Provide the service: authenticate, deliver feeds, route messages, enforce privacy settings.</li>
            <li>Safety & moderation: detect spam, abuse, illegal content; enforce Terms.</li>
            <li>Improve the product: aggregated analytics (no PII), feature usage, performance metrics.</li>
            <li>Legal compliance: respond to valid legal requests.</li>
          </ul>
          <p>We do <strong>not</strong> sell your data, show targeted ads, or build advertising profiles.</p>
        `
      },
      {
        heading: 'Your rights',
        html: `
          <ul>
            <li>Access, correct, or delete your data via <a routerLink="/profile/edit">Edit profile</a> or email <a href="mailto:privacy@mindconnect.example">privacy@mindconnect.example</a>.</li>
            <li>Export all your data (JSON + media) — coming soon.</li>
            <li>Object to processing or restrict certain uses.</li>
            <li>Withdraw consent (e.g., for optional analytics) at any time.</li>
          </ul>
        `
      },
      {
        heading: 'Retention',
        html: `
          <p>Account data: kept while your account exists. Deleted within 30 days of account deletion.
          Messages: retained until all participants delete the conversation. Logs: ≤ 30 days. Backups: ≤ 90 days.</p>
        `
      },
      {
        heading: 'Cookies',
        html: `
          <p>We use only essential cookies: a secure, HttpOnly, SameSite=Lax refresh token cookie for session management.
          No tracking, analytics, or third-party cookies.</p>
        `
      },
      {
        heading: 'Contact',
        html: `
          <p>Questions? Email <a href="mailto:privacy@mindconnect.example">privacy@mindconnect.example</a>.</p>
        `
      }
    ]
  },
  terms: {
    title: 'Terms of Service · MindConnect',
    description: 'Terms governing use of MindConnect.',
    sections: [
      {
        heading: 'Acceptance',
        html: `
          <p>By creating an account or using MindConnect, you agree to these Terms. If you don’t agree, don’t use the service.</p>
        `
      },
      {
        heading: 'Eligibility',
        html: `
          <p>You must be at least 13 years old (or the age of digital consent in your jurisdiction). By using MindConnect you represent you meet this requirement.</p>
        `
      },
      {
        heading: 'Your content & license',
        html: `
          <p>You retain ownership of content you post. By posting, you grant MindConnect a worldwide, non-exclusive, royalty-free license to host, store, display, and distribute your content as part of the service (including via feeds, search, and APIs) — solely to operate and improve MindConnect.</p>
          <p>You are responsible for your content. Don’t post illegal material, hate speech, harassment, spam, malware, or anything that violates others’ rights.</p>
        `
      },
      {
        heading: 'Privacy',
        html: `
          <p>Your privacy choices are respected. See our <a routerLink="/privacy">Privacy Policy</a> for details on data collection, use, and your rights.</p>
        `
      },
      {
        heading: 'Prohibited conduct',
        html: `
          <ul>
            <li>Impersonation, fake accounts, or automated scraping.</li>
            <li>Harassment, threats, doxxing, hate speech.</li>
            <li>Spam, bots, unauthorized automation.</li>
            <li>Reverse engineering, circumventing security, or exploiting vulnerabilities.</li>
          </ul>
        `
      },
      {
        heading: 'Enforcement',
        html: `
          <p>We may remove content, limit features, suspend, or terminate accounts that violate these Terms.
          You can appeal by emailing <a href="mailto:appeals@mindconnect.example">appeals@mindconnect.example</a>.</p>
        `
      },
      {
        heading: 'Disclaimer & liability',
        html: `
          <p>MindConnect is provided “as is” without warranties. We aren’t liable for indirect, incidental, or consequential damages, or for user-generated content. Some jurisdictions don’t allow certain disclaimers — they may not apply to you.</p>
        `
      },
      {
        heading: 'Changes',
        html: `
          <p>We may update these Terms. Material changes will be announced in-app and/or by email. Continued use after changes means acceptance.</p>
        `
      },
      {
        heading: 'Governing law',
        html: `
          <p>These Terms are governed by the laws of the State of Delaware, USA, without regard to conflict-of-law principles.</p>
        `
      },
      {
        heading: 'Contact',
        html: `
          <p>Questions about these Terms? Email <a href="mailto:legal@mindconnect.example">legal@mindconnect.example</a>.</p>
        `
      }
    ]
  }
};

@Component({
  selector: 'app-info-page',
  standalone: true,
  imports: [RouterLink],
  template: `
    <section class="info-page">
      <header class="info-header">
        <h1>{{ pageData.title.replace(' · MindConnect', '') }}</h1>
        <p class="info-lead">{{ pageData.description }}</p>
      </header>

      <div class="info-body">
        @for (section of pageData.sections; track section.heading) {
          <article class="info-section">
            <h2>{{ section.heading }}</h2>
            <div class="info-content" [innerHTML]="section.html"></div>
          </article>
        }
      </div>
    </section>
  `,
  styles: [`
    .info-page {
      max-width: 760px;
      margin: 0 auto;
      padding: 2.5rem 1.5rem 3rem;
    }

    .info-header {
      margin-bottom: 2.5rem;
      text-align: center;
    }

    .info-header h1 {
      font-size: 2.25rem;
      font-weight: 800;
      letter-spacing: -0.03em;
      color: var(--ig-text);
      margin: 0 0 0.75rem;
    }

    .info-lead {
      color: var(--ig-text-muted);
      font-size: 1.05rem;
      line-height: 1.6;
      margin: 0;
      max-width: 600px;
      margin-left: auto;
      margin-right: auto;
    }

    .info-body {
      display: flex;
      flex-direction: column;
      gap: 2rem;
    }

    .info-section {
      border-top: 1px solid var(--ig-border);
      padding-top: 1.75rem;
    }

    .info-section:first-child {
      border-top: none;
      padding-top: 0;
    }

    .info-section h2 {
      font-size: 1.35rem;
      font-weight: 700;
      color: var(--ig-text);
      margin: 0 0 0.85rem;
    }

    .info-content {
      color: var(--ig-text-secondary);
      font-size: 0.95rem;
      line-height: 1.7;
    }

    .info-content p { margin: 0 0 0.75rem; }
    .info-content p:last-child { margin-bottom: 0; }
    .info-content ul, .info-content ol { margin: 0.5rem 0 0.75rem 1.25rem; }
    .info-content li { margin: 0.35rem 0; }
    .info-content a { color: var(--ig-blue); text-decoration: underline; }
    .info-content a:hover { color: var(--ig-blue-hover); }
    .info-content code { background: #f2f2f2; padding: 0.1rem 0.35rem; border-radius: 4px; font-size: 0.85em; }
    .info-content strong { color: var(--ig-text); font-weight: 600; }
    .info-content table { width: 100%; border-collapse: collapse; margin: 0.75rem 0; font-size: 0.85rem; }
    .info-content th, .info-content td { border: 1px solid var(--ig-border); padding: 0.5rem 0.75rem; text-align: left; }
    .info-content th { background: var(--ig-surface-subtle); font-weight: 600; }

    @media (max-width: 600px) {
      .info-page { padding: 2rem 1rem 2.5rem; }
      .info-header h1 { font-size: 1.75rem; }
    }
  `]
})
export class InfoPage {
  private route = inject(Title);
  private meta = inject(Meta);
  pageData!: PageData;

  constructor() {
    // Resolve page from URL
    const url = window.location.pathname.slice(1); // remove leading /
    const pageId = (PAGES as Record<string, PageData>)[url] ? url as PageId : 'about';
    this.pageData = PAGES[pageId];
    this.route.setTitle(this.pageData.title);
    this.meta.updateTag({ name: 'description', content: this.pageData.description });
  }
}