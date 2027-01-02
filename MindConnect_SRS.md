---
title: ""
subtitle: "Software Requirements Specification and Initial System Design"
date: "18 December 2026"
---

**Document ID:** SH-SRS-001  
**Version:** 1.0 (Draft baseline)  
**Status:** Initial project baseline  
**Product type:** Hybrid social networking web application  
**Frontend:** Angular  
**Backend:** Java / Spring Boot  
**Architecture:** Full microservices  
**Primary database:** PostgreSQL  

---

## Document control

| Item | Value |
|---|---|
| Project | MindConnect |
| Document | Software Requirements Specification (SRS) and Initial System Design |
| Version | 1.0 |
| Status | Draft baseline for implementation planning |
| Audience | Product owner, software engineers, testers and project reviewers |
| Approval | Pending project-owner review |

### Revision history

| Version | Date | Description |
|---|---|---|
| 0.1 | 18 December 2026 | Initial scope and technology decisions |
| 1.0 | 18 December 2026 | Refined requirements, business rules, service boundaries, data model, APIs and delivery plan |

## Table of contents

1. Introduction
2. Product scope and release plan
3. Overall description
4. Actors and use cases
5. Business rules
6. Functional requirements
7. Non-functional requirements
8. System architecture
9. Data design
10. API design
11. Event-driven integration
12. Security and privacy
13. User interface requirements
14. Testing and quality assurance
15. Deployment and operations
16. Risks and mitigations
17. Implementation roadmap
18. Acceptance criteria and open decisions
19. Glossary

---

# 1. Introduction

## 1.1 Purpose

This document specifies the functional requirements, non-functional requirements and initial system design for MindConnect. It establishes a shared baseline for implementation, testing and technical review. It is intended to be refined as detailed API contracts, database migrations, user-interface designs and operational requirements are produced.

## 1.2 Product vision

MindConnect is a web-based social network combining two common social interaction models:

- An Instagram-inspired model for following accounts, publishing image-based content, viewing stories and interacting with posts.
- A Facebook-inspired model for mutual friendships, friend requests, groups, community posts and private communication.

Users can publish text and image posts, build social connections, browse a personalized feed, communicate with other users and participate in groups.

## 1.3 Goals

The project shall:

1. Deliver a functional, responsive social networking web application.
2. Demonstrate sound software engineering practices, including requirements traceability, domain boundaries, API contracts, testing and automation.
3. Demonstrate a full microservices architecture using Java and Spring Boot.
4. Use PostgreSQL for service-owned relational data and object storage for image files.
5. Support asynchronous business events and real-time messaging.
6. Provide a maintainable codebase suitable for a software-engineering portfolio.

## 1.4 Intended audience

This document is intended for the project owner, frontend and backend developers, testers, reviewers and anyone evaluating the architecture or implementation.

## 1.5 Definitions and abbreviations

| Term | Definition |
|---|---|
| Account | A user's authenticated identity on MindConnect |
| Profile | Public-facing or connection-restricted information associated with an account |
| Friend | A mutual relationship created after a friend request is accepted |
| Follower | A user subscribed to another user's content; the relationship is directional |
| Feed | A paginated timeline of posts that may be relevant to a user |
| Story | Temporary image content that expires after 24 hours |
| Group | A community space with membership and group-level permissions |
| API Gateway | The frontend's primary backend entry point |
| Microservice | An independently deployable service responsible for a business capability |
| Outbox pattern | A pattern that stores an event in the same local transaction as the business change before publishing it asynchronously |
| SRS | Software Requirements Specification |
| JWT | JSON Web Token |
| RBAC | Role-Based Access Control |
| ADR | Architecture Decision Record |

## 1.6 References and standards

Implementation decisions should be checked against current versions of the relevant official documentation, including Angular, Spring Boot, Spring Security, PostgreSQL, RabbitMQ, Docker, MinIO, OpenAPI and OWASP guidance. Specific library versions are intentionally not locked in this SRS; they should be recorded in the repository's dependency-management files when the project is initialized.

---

# 2. Product scope and release plan

## 2.1 Confirmed product decisions

| Area | Decision |
|---|---|
| Product | Hybrid Instagram- and Facebook-inspired social network |
| Connections | Friends and followers are both supported |
| Initial media | Text and images; no video in the initial scope |
| Stories | Image stories with a 24-hour lifetime |
| Architecture | Full microservices architecture |
| Backend | Java with Spring Boot |
| Frontend | Angular with TypeScript |
| Database | PostgreSQL, with independent ownership per service |
| Messaging | RabbitMQ for asynchronous events |
| Object storage | MinIO for local development; compatible object storage may be used later |
| API style | REST/JSON; WebSocket for real-time messaging |
| Delivery objective | Portfolio-level project |

## 2.2 Release 1 — Core social network

Release 1 shall include:

- Account registration, login, logout and password-reset flow.
- User profiles and account privacy settings.
- Friend requests, friendships, following, follow requests and blocking.
- Text and image posts with audience settings.
- Likes/reactions, comments and post sharing.
- A chronological feed with cursor pagination.
- Image stories, story views and automatic expiry.
- In-app notifications.
- One-to-one messaging with real-time delivery.
- User and content reporting, with a basic moderation workflow.

## 2.3 Release 2 — Community capabilities

Release 2 shall extend the platform with:

- Public and private groups.
- Group creation, discovery and membership requests.
- Group roles and moderation.
- Group posts and discussions.
- Improved content and user search.

The Group Service is part of the target architecture from the beginning, but its complete end-user functionality may be delivered in Release 2.

## 2.4 Out of scope

The following are excluded from the initial project baseline:

- Video reels and short-form video hosting.
- Live streaming and video/voice calls.
- Marketplace and payment processing.
- Advertising and paid promotion.
- Event management.
- Machine-learning-based recommendations.
- Native iOS and Android applications.

## 2.5 Success measures

The project will be considered a successful portfolio implementation when:

- A user can register, sign in and manage a profile.
- Two users can establish friendship and follower relationships.
- A user can upload an image and publish a post with a selected audience.
- Eligible users can view, react to and comment on posts.
- Feed results are paginated and respect content visibility rules.
- A user can publish and view stories that expire after 24 hours.
- A user can exchange messages with another eligible user.
- Asynchronous events are handled safely when delivered more than once.
- Services can be started locally using documented infrastructure configuration.
- Automated tests cover key business rules and authorization paths.

---

# 3. Overall description

## 3.1 Product perspective

MindConnect is a browser-based application. The Angular client communicates with backend services through an API Gateway. Business capabilities are implemented as independently deployable Spring Boot services. Each business service owns its data and exposes it through APIs and/or domain events rather than allowing other services to query its database directly.

## 3.2 User classes

| Actor | Description | Typical capabilities |
|---|---|---|
| Visitor | Unauthenticated person | Register, log in and view explicitly permitted public information |
| Registered user | Authenticated platform user | Manage profile, connect, publish, interact, message and join groups |
| Group administrator | User with an administrative role in a group | Configure group, manage members and moderate group content |
| Moderator | Platform or delegated moderator | Review reports and apply moderation actions within assigned permissions |
| Platform administrator | Trusted platform operator | Manage platform-level accounts, roles, policies and audit records |

## 3.3 Operating environment

- Modern desktop and mobile web browsers.
- Angular single-page application.
- Java/Spring Boot backend services.
- PostgreSQL relational databases.
- RabbitMQ message broker.
- MinIO or compatible object storage for images.
- Docker Compose for local development and integration testing.

## 3.4 Assumptions and dependencies

1. Users have access to a modern web browser and an internet connection.
2. Email delivery for verification and password reset may initially use a development mail server or sandbox provider.
3. MinIO is the default local object-storage implementation; production storage is a deployment decision.
4. The first feed implementation is chronological, not algorithmically ranked.
5. Messaging in Release 1 is one-to-one and primarily text-based.
6. The project uses UUID identifiers for resources referenced across services.
7. Each service owns its database, even if multiple databases run on one local PostgreSQL instance during development.
8. Event delivery is at least once; consumers must be idempotent.

## 3.5 Constraints

- Services must not directly read or write another service's database.
- No distributed database transaction is assumed across services.
- Cross-service consistency is achieved through APIs, domain events, retries and compensating actions where necessary.
- Images are stored in object storage; PostgreSQL stores metadata and object keys, not image binaries.
- All protected operations require authentication and resource-level authorization.

---

# 4. Actors and use cases

## 4.1 Main use cases

| ID | Actor | Use case | Outcome |
|---|---|---|---|
| UC-01 | Visitor | Register account | New account is created and a profile is provisioned |
| UC-02 | Visitor / User | Authenticate | User receives an authenticated session |
| UC-03 | User | Manage profile | User updates permitted profile fields and privacy settings |
| UC-04 | User | Send friend request | A pending request is created |
| UC-05 | User | Accept friend request | A mutual friendship is established |
| UC-06 | User | Follow account | Follow relationship is accepted or a follow request is created |
| UC-07 | User | Publish post | Post and associated media references are persisted |
| UC-08 | User | Interact with post | Reaction, comment or share is recorded when authorized |
| UC-09 | User | View feed | A paginated list of authorized posts is returned |
| UC-10 | User | Publish/view story | Image story is available to its permitted audience until expiry |
| UC-11 | User | Send message | Message is persisted and delivered to an eligible conversation |
| UC-12 | User | Manage notifications | Notifications are listed and marked as read |
| UC-13 | User | Report content or account | A moderation report is submitted |
| UC-14 | Moderator | Review report | Report is resolved with an auditable action |
| UC-15 | User | Create/join group | Group or membership request is created |
| UC-16 | Group administrator | Manage group | Group settings and membership are administered |

## 4.2 Use-case diagram

```mermaid
flowchart LR
    V[Visitor]
    U[Registered User]
    M[Moderator]
    A[Platform Administrator]
    subgraph S[MindConnect]
      R([Register / Login])
      P([View Public Profile])
      MP([Manage Profile])
      F([Friend Requests])
      FL([Follow / Unfollow])
      C([Publish Posts])
      I([Like / Comment / Share])
      FD([View Feed])
      ST([Publish / View Stories])
      MSG([Send Messages])
      N([Manage Notifications])
      G([Manage Groups])
      REP([Report Content])
      REV([Review Reports])
      ADM([Manage Platform Users])
    end
    V --> R
    V --> P
    U --> MP
    U --> F
    U --> FL
    U --> C
    U --> I
    U --> FD
    U --> ST
    U --> MSG
    U --> N
    U --> G
    U --> REP
    M --> REV
    A --> ADM
    A --> REV
```

## 4.3 Primary user journeys

### Journey A — Registration and first session

1. Visitor submits registration details.
2. Auth Service validates the email, username and password policy.
3. Auth Service creates the account and records a `UserRegistered` outbox event.
4. Profile Service consumes the event and creates the initial profile.
5. The user verifies their email if email verification is enabled for the environment.
6. The user authenticates and receives an access token and refresh-session mechanism.

Profile provisioning is asynchronous. The UI should show a provisioning/loading state or retry profile retrieval until the profile is ready; registration must not assume that a cross-service transaction occurred.

### Journey B — Establishing a friendship

1. User A opens User B's profile.
2. User A sends a friend request.
3. Social Graph Service verifies that no block or conflicting relationship prevents the request.
4. A pending request is saved and `FriendRequestCreated` is published.
5. Notification Service creates a notification for User B.
6. User B accepts the request.
7. Social Graph Service creates the canonical friendship record and publishes `FriendshipEstablished`.
8. Feed and Notification Services process the event as appropriate.

### Journey C — Publishing an image post

1. User selects an image and enters a caption and audience.
2. Angular requests an upload authorization from Media Service.
3. Media Service creates a pending media record and returns a short-lived upload target.
4. The browser uploads the file to object storage.
5. Media Service verifies the completed object, file type and size, then marks the asset `READY`.
6. Angular submits the post and media ID to Content Service.
7. Content Service verifies ownership and readiness of the media asset, then persists the post and an outbox event.
8. Feed and Notification Services process `PostPublished` asynchronously.

### Journey D — Sending a message

1. User A opens an existing conversation or starts a permitted conversation with User B.
2. Messaging Service verifies conversation membership and messaging permissions.
3. User A sends a message over the messaging API or WebSocket.
4. Messaging Service persists the message before acknowledging it.
5. If User B is connected, the message is pushed over WebSocket; otherwise it remains available for retrieval later.
6. A `MessageSent` event can be consumed by Notification Service according to the recipient's preferences.

---

# 5. Business rules

## 5.1 Identity and account rules

| ID | Rule |
|---|---|
| BR-01 | Email addresses and usernames must be unique after normalization. |
| BR-02 | A user cannot create a relationship with their own account. |
| BR-03 | Account status controls whether a user can authenticate or perform platform actions. |
| BR-04 | Passwords must never be stored in plaintext. |

## 5.2 Friendship and following rules

| ID | Rule |
|---|---|
| BR-05 | Friendship is mutual and is created only after a friend request is accepted. |
| BR-06 | Following is directional; A following B does not imply B follows A. |
| BR-07 | Friendship and following are independent relationships. Accepting a friend request does not automatically create a follow relationship. |
| BR-08 | A public account accepts follow requests automatically. |
| BR-09 | A private account requires approval before a follow relationship becomes active. |
| BR-10 | There can be only one pending friend request between a pair of users at a time. The pair is treated as unordered. |
| BR-11 | There can be only one follow relationship/request for a given follower-followee pair. |
| BR-12 | Blocking prevents both parties from accessing each other's protected content or starting new interactions. |
| BR-13 | When a block is created, existing friendship and follow relationships between the two accounts are removed or deactivated, and pending requests are invalidated. |

## 5.3 Visibility and interaction rules

| ID | Rule |
|---|---|
| BR-14 | Every post has one audience: `PUBLIC`, `FRIENDS`, `FOLLOWERS` or `ONLY_ME`. |
| BR-15 | On a public account, `PUBLIC` content can be viewed by anyone, subject to block and moderation rules. |
| BR-16 | On a private account, even `PUBLIC` posts are restricted to the account owner and approved connections; the `PUBLIC` setting does not override account privacy. |
| BR-17 | `FRIENDS` content is visible to accepted friends, subject to block and moderation rules. |
| BR-18 | `FOLLOWERS` content is visible to approved followers, subject to block and moderation rules. |
| BR-19 | `ONLY_ME` content is visible only to its owner. |
| BR-20 | A viewer must pass both account-level privacy and post-audience checks. The more restrictive rule wins. |
| BR-21 | A reaction or comment is allowed only when the user can view the post and the post has not disabled that interaction. |
| BR-22 | Sharing a post must not grant a wider audience than the original post permits. A share must be re-authorized against the original content. |
| BR-23 | A feed entry is only a candidate reference; it is not proof that the viewer is authorized to see the post. |
| BR-24 | Blocking, privacy changes, unfollowing and friendship removal must be reflected in authorization decisions even if a feed projection is stale. |

## 5.4 Content and story rules

| ID | Rule |
|---|---|
| BR-25 | Users may edit or delete only content they own, unless an authorized moderator performs a moderation action. |
| BR-26 | A reaction is unique per user and post; changing reaction type updates the existing reaction. |
| BR-27 | A story expires 24 hours after its publication timestamp. |
| BR-28 | Expired stories must not appear in active story feeds. Physical deletion may occur later through a cleanup process, subject to retention policy. |
| BR-29 | Media must be in `READY` state before it can be attached to a post or story. |

## 5.5 Messaging and group rules

| ID | Rule |
|---|---|
| BR-30 | A user can read a conversation only if they are a member of that conversation. |
| BR-31 | Messaging permission is checked when a conversation is created and when a new message is sent. |
| BR-32 | A group has an explicit visibility setting, membership policy and role model. |
| BR-33 | Private-group content is visible only to authorized members and administrators. |
| BR-34 | Group-level permissions do not override platform-level blocks, account status or moderation restrictions. |

## 5.6 Event-processing rules

| ID | Rule |
|---|---|
| BR-35 | Domain events have unique event IDs and schema versions. |
| BR-36 | Consumers must tolerate duplicate event delivery. |
| BR-37 | Critical business changes and their outbox records are saved in the same local database transaction. |
| BR-38 | Failed event processing must be retried according to a documented policy and eventually moved to a dead-letter queue for investigation. |

---

# 6. Functional requirements

Priority meanings: **Must** = required for Release 1; **Should** = important but can follow core functionality; **Could** = optional enhancement or later release.

## FR-01 — Authentication and account management

| ID | Requirement | Priority |
|---|---|---|
| FR-01.1 | The system shall allow a visitor to register using an email address, username and password. | Must |
| FR-01.2 | The system shall validate email and username uniqueness after normalization. | Must |
| FR-01.3 | The system shall validate password length and strength according to a documented password policy. | Must |
| FR-01.4 | The system shall allow a user to log in and log out. | Must |
| FR-01.5 | The system shall issue short-lived access tokens and support refresh-token rotation. | Must |
| FR-01.6 | The system shall allow a user to revoke a refresh session on logout. | Must |
| FR-01.7 | The system shall provide a password-reset workflow using a time-limited, single-use token. | Should |
| FR-01.8 | The system shall support account deactivation. | Should |
| FR-01.9 | The system shall support email verification before enabling selected account actions. | Should |
| FR-01.10 | The system shall rate-limit sensitive authentication operations. | Must |

**Acceptance criteria:** Valid credentials produce an authenticated session. Invalid credentials do not. Replayed, expired or revoked refresh tokens cannot obtain a new access token.

## FR-02 — User profiles and privacy

| ID | Requirement | Priority |
|---|---|---|
| FR-02.1 | Users shall be able to create and update their profile information. | Must |
| FR-02.2 | Users shall be able to set a display name, biography and profile image. | Must |
| FR-02.3 | Users shall be able to configure their account as public or private. | Must |
| FR-02.4 | Users shall be able to configure supported messaging/privacy preferences. | Should |
| FR-02.5 | Users shall be able to view permitted profile information. | Must |
| FR-02.6 | Users shall be able to view their own posts, friends, followers and following lists. | Must |
| FR-02.7 | Users shall be able to deactivate their account. | Should |

**Acceptance criteria:** A user can update their profile. A private profile does not expose restricted information to an unauthorized visitor. The service records a privacy-change event when a setting affecting other services is modified.

## FR-03 — Social relationships

| ID | Requirement | Priority |
|---|---|---|
| FR-03.1 | Users shall be able to send friend requests. | Must |
| FR-03.2 | Recipients shall be able to accept or reject friend requests. | Must |
| FR-03.3 | Users shall be able to cancel outgoing friend requests. | Must |
| FR-03.4 | Users shall be able to remove existing friends. | Must |
| FR-03.5 | Users shall be able to follow and unfollow accounts. | Must |
| FR-03.6 | Users shall be able to approve or reject follow requests for private accounts. | Must |
| FR-03.7 | Users shall be able to block and unblock accounts. | Must |
| FR-03.8 | Users shall be able to view paginated lists of friends, followers and following. | Should |

**Acceptance criteria:** Duplicate active relationships are prevented. A private account does not gain a new active follower until the follow request is approved. Blocking removes or deactivates conflicting relationships and prevents new interactions.

## FR-04 — Posts and interactions

| ID | Requirement | Priority |
|---|---|---|
| FR-04.1 | Users shall be able to publish text posts. | Must |
| FR-04.2 | Users shall be able to publish posts containing one or more images. | Must |
| FR-04.3 | Users shall be able to select a post audience. | Must |
| FR-04.4 | Users shall be able to edit or delete their own posts. | Must |
| FR-04.5 | Users shall be able to react to and remove a reaction from a post. | Must |
| FR-04.6 | Users shall be able to add, edit and delete comments they own. | Must |
| FR-04.7 | Users shall be able to share posts subject to original-post permissions. | Should |
| FR-04.8 | Users shall be able to report inappropriate content. | Must |
| FR-04.9 | Users shall be able to view permitted post details and interaction counts. | Must |

**Acceptance criteria:** Unauthorized users cannot retrieve, react to or comment on restricted posts. A media attachment must belong to the requesting user and be ready before a post can be created.

## FR-05 — News feed

| ID | Requirement | Priority |
|---|---|---|
| FR-05.1 | The system shall provide a personalized feed of posts from eligible social connections. | Must |
| FR-05.2 | The system shall exclude posts that the viewer is not authorized to access. | Must |
| FR-05.3 | The initial feed shall be ordered chronologically. | Must |
| FR-05.4 | The system shall support cursor-based pagination. | Must |
| FR-05.5 | The system shall update feed projections when relevant post or relationship events are received. | Must |
| FR-05.6 | The system should support feed refresh without duplicating entries. | Should |

**Acceptance criteria:** The feed returns entries in stable chronological order and exposes a continuation cursor when more results exist. Every returned post passes current authorization checks.

## FR-06 — Stories

| ID | Requirement | Priority |
|---|---|---|
| FR-06.1 | Users shall be able to publish image stories. | Must |
| FR-06.2 | The system shall set story expiry to 24 hours after publication. | Must |
| FR-06.3 | Users shall be able to view active stories from eligible accounts. | Must |
| FR-06.4 | The system shall record story views. | Should |
| FR-06.5 | Story owners shall be able to view eligible story-viewer information. | Should |
| FR-06.6 | The system shall exclude expired stories from active story feeds. | Must |

**Acceptance criteria:** A story is unavailable in active story retrieval after its expiry timestamp, even if background cleanup has not yet deleted its record.

## FR-07 — Notifications

| ID | Requirement | Priority |
|---|---|---|
| FR-07.1 | The system shall create notifications for supported social interactions. | Must |
| FR-07.2 | Users shall be able to view a paginated notification list. | Must |
| FR-07.3 | Users shall be able to mark individual notifications as read. | Must |
| FR-07.4 | The system shall provide an unread notification count. | Should |
| FR-07.5 | The system shall avoid duplicate notifications when an event is delivered more than once. | Must |
| FR-07.6 | The system should support per-category notification preferences. | Could |

## FR-08 — Messaging

| ID | Requirement | Priority |
|---|---|---|
| FR-08.1 | Users shall be able to create one-to-one conversations when messaging policy permits. | Must |
| FR-08.2 | Users shall be able to send and receive text messages. | Must |
| FR-08.3 | The system shall persist a message before acknowledging successful submission. | Must |
| FR-08.4 | The system shall deliver messages in real time when the recipient is connected. | Must |
| FR-08.5 | Users shall be able to retrieve conversation history using pagination. | Must |
| FR-08.6 | The system shall track message delivery/read state at a defined level. | Should |
| FR-08.7 | The system shall verify conversation membership for every read and write operation. | Must |
| FR-08.8 | The system should support message requests for users who are not eligible for direct messaging. | Should |

## FR-09 — Groups

| ID | Requirement | Priority |
|---|---|---|
| FR-09.1 | Users shall be able to create public or private groups. | Should |
| FR-09.2 | Users shall be able to discover groups that are visible to them. | Should |
| FR-09.3 | Users shall be able to join public groups according to group policy. | Should |
| FR-09.4 | Users shall be able to request membership in private groups. | Should |
| FR-09.5 | Group administrators shall be able to approve or reject membership requests. | Should |
| FR-09.6 | Authorized members shall be able to publish group posts. | Should |
| FR-09.7 | Group administrators shall be able to manage members and moderators. | Should |

## FR-10 — Reporting and moderation

| ID | Requirement | Priority |
|---|---|---|
| FR-10.1 | Users shall be able to report a profile, post or comment. | Must |
| FR-10.2 | Moderators shall be able to view and review assigned reports. | Must |
| FR-10.3 | Authorized moderators shall be able to hide or remove content. | Must |
| FR-10.4 | Administrators shall be able to manage platform-level user access and roles. | Should |
| FR-10.5 | Administrative and moderation actions shall be recorded in an audit log. | Must |

---

# 7. Non-functional requirements

The following targets are initial engineering objectives for a portfolio environment. They must be measured under a documented test setup and adjusted if the deployment environment changes.

| ID | Requirement | Verification method |
|---|---|---|
| NFR-01 Performance | At a documented load of 100 concurrent simulated users, ordinary read APIs should achieve a 95th-percentile response time below 500 ms, excluding media transfer and external dependencies. | k6 load test and API metrics |
| NFR-02 Scalability | Business services shall be independently deployable and capable of horizontal scaling where their state model permits. | Deployment and design review |
| NFR-03 Security | Protected APIs shall authenticate callers and enforce resource-level authorization. | Automated authorization tests and security review |
| NFR-04 Password storage | Passwords shall be hashed using a modern password hashing algorithm, such as Argon2id, with appropriate parameters. | Configuration and code review |
| NFR-05 Reliability | Critical event publication shall use an outbox or equivalent reliable-publishing mechanism. | Integration and failure-injection tests |
| NFR-06 Idempotency | Event consumers shall safely handle duplicate delivery. | Duplicate-event tests |
| NFR-07 Data ownership | Each business service shall be the sole writer of its owned database. | Architecture and repository review |
| NFR-08 Pagination | Large collections shall use bounded pagination; feed and message history shall support cursor pagination. | API tests |
| NFR-09 Observability | Services shall expose health/readiness checks and structured logs with correlation identifiers. | Operational smoke tests |
| NFR-10 Testability | Core business rules shall have unit and integration test coverage; key user journeys shall have end-to-end tests. | CI test reports |
| NFR-11 Transport security | Deployed environments shall use HTTPS for client and service traffic where applicable. | Deployment/security review |
| NFR-12 Maintainability | APIs, events, environment variables and database migrations shall be version-controlled and documented. | Repository review |
| NFR-13 Backup and recovery | Database and object-storage backup/restore procedures shall be documented and tested before production use. | Recovery exercise |
| NFR-14 Privacy | Personal data shall be limited to what is needed for the product and handled under a documented retention/deletion policy. | Privacy and data-flow review |
| NFR-15 Accessibility | Core web journeys should be keyboard-operable and use semantic labels and sufficient contrast. | Manual and automated accessibility checks |

---

# 8. System architecture

## 8.1 Architectural style

MindConnect shall use a full microservices architecture. Services are organized around business capabilities and bounded contexts. Each service is independently deployable and owns its persistence. The architecture uses:

- Synchronous REST/HTTP for operations requiring an immediate response.
- Asynchronous RabbitMQ events for downstream reactions and read-model updates.
- WebSocket communication for real-time messaging.
- PostgreSQL for relational data.
- MinIO or compatible object storage for image binaries.
- An API Gateway as the Angular application's backend entry point.

## 8.2 High-level architecture diagram

```mermaid
flowchart TB
    UI[Angular Web Application] --> GW[Spring Cloud API Gateway]
    GW --> AUTH[Auth Service]
    GW --> PROFILE[Profile Service]
    GW --> SOCIAL[Social Graph Service]
    GW --> MEDIA[Media Service]
    GW --> CONTENT[Content Service]
    GW --> FEED[Feed Service]
    GW --> STORY[Story Service]
    GW --> MSG[Messaging Service]
    GW --> NOTIFY[Notification Service]
    GW --> GROUP[Group Service]

    AUTH --> D1[(auth_db)]
    PROFILE --> D2[(profile_db)]
    SOCIAL --> D3[(social_db)]
    MEDIA --> D4[(media_db)]
    CONTENT --> D5[(content_db)]
    FEED --> D6[(feed_db)]
    STORY --> D7[(story_db)]
    MSG --> D8[(messaging_db)]
    NOTIFY --> D9[(notification_db)]
    GROUP --> D10[(group_db)]

    MEDIA --> OBJ[(MinIO Object Storage)]
    AUTH --> MQ[(RabbitMQ)]
    PROFILE --> MQ
    SOCIAL --> MQ
    MEDIA --> MQ
    CONTENT --> MQ
    STORY --> MQ
    MSG --> MQ
    GROUP --> MQ
    MQ --> FEED
    MQ --> NOTIFY
    MQ --> PROFILE
    MQ --> SOCIAL
```

## 8.3 Service catalogue and ownership

| Service | Responsibilities | Owned database / key tables |
|---|---|---|
| API Gateway | Routing, CORS, rate limiting, request correlation and edge-level policy | No business database |
| Auth Service | Registration, credentials, login, tokens, refresh sessions and account status | `auth_db`: `auth_user`, `refresh_session`, `password_reset_token`, `role` |
| Profile Service | Profile fields, avatar references, account visibility and user preferences | `profile_db`: `user_profile`, `privacy_settings` |
| Social Graph Service | Friend requests, friendships, follows, follow requests and blocks | `social_db`: `friend_request`, `friendship`, `follow_relationship`, `user_block` |
| Media Service | Upload authorization, image metadata, validation, object keys and media lifecycle | `media_db`: `media_asset`, `media_upload` |
| Content Service | Posts, post-media associations, comments, reactions, shares and reports | `content_db`: `post`, `post_media`, `comment`, `reaction`, `post_share`, `content_report` |
| Feed Service | Timeline candidate entries, pagination state and feed projections | `feed_db`: `feed_entry`, `feed_checkpoint` |
| Story Service | Story publishing, visibility, expiry and views | `story_db`: `story`, `story_view` |
| Messaging Service | Conversations, participants, messages and delivery/read state | `messaging_db`: `conversation`, `conversation_member`, `message` |
| Notification Service | Notification records, preferences, read state and deduplication | `notification_db`: `notification`, `notification_preference`, `processed_event` |
| Group Service | Groups, membership, requests, roles and group settings | `group_db`: `social_group`, `group_membership`, `group_invitation` |

## 8.4 Service boundary rules

1. A service is the authoritative owner of its data.
2. Other services must use the owner's API or consume events; they must not query the owner's tables.
3. Cross-service references use UUIDs, not cross-database foreign keys.
4. Services validate JWTs locally using trusted signing keys or issuer metadata; the API Gateway is not the only security boundary.
5. Synchronous calls must use timeouts and bounded retries. Retries must not duplicate non-idempotent actions.
6. Events represent facts that have already happened, such as `PostPublished` or `FriendshipEstablished`.
7. Shared event envelopes and API error formats should be maintained as versioned contracts, not as a shared business database or tightly coupled domain model.

## 8.5 Service interaction patterns

| Interaction | Preferred approach | Example |
|---|---|---|
| User-facing request requiring immediate result | REST | Create a post, retrieve a profile |
| Downstream side effect | RabbitMQ event | Generate notification after a like |
| Real-time message delivery | WebSocket plus durable message storage | Deliver a persisted chat message |
| Cross-service authorization check | Owner API or a carefully maintained permission projection | Verify media ownership or post visibility |
| Feed construction | Event-driven candidate projection plus batch content retrieval/authorization | Add eligible post references to feed |

## 8.6 Feed generation design

The initial Feed Service shall maintain a denormalized list of candidate post references. When it receives `PostPublished`, it determines which users may be candidates for that post and creates feed entries. When a user requests a feed, Feed Service retrieves candidate entries using cursor pagination and asks Content Service to return the corresponding posts after applying current visibility rules.

Feed entries are not authorization grants. A block, privacy change, unfollow, friendship removal or group membership change may make a previously created entry inaccessible. Current authorization must be checked before content is returned. If the authorization service is unavailable, the system must fail closed for protected content.

A later version may use a hybrid fan-out-on-write and fan-out-on-read strategy for users with very large audiences.

## 8.7 Media storage design

Image binaries shall be stored in MinIO or compatible object storage. PostgreSQL stores media metadata such as owner, object key, MIME type, byte size, dimensions, checksum and processing status. The browser may upload directly to object storage using a short-lived, restricted upload URL. Media Service verifies upload completion and file contents before marking an asset `READY`.

---

# 9. Data design

## 9.1 General database conventions

- Use UUID primary keys for entities referenced across services.
- Use `TIMESTAMPTZ` for timestamps stored in UTC.
- Use database constraints for uniqueness, valid states and ownership-local invariants.
- Add `created_at` and, where useful, `updated_at` fields.
- Use soft deletion only where restoration, moderation history or audit requirements justify it; define retention separately.
- Use Flyway for service-specific database migrations.
- Do not store images or other large binary assets in PostgreSQL.

## 9.2 Auth Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `auth_user` | `id UUID PK`, `email`, `normalized_email`, `username`, `normalized_username`, `password_hash`, `status`, `created_at`, `updated_at` | Unique normalized email and username; index on status |
| `refresh_session` | `id UUID PK`, `user_id UUID`, `token_hash`, `expires_at`, `revoked_at`, `created_at` | Index on user ID and expiry; token hash unique |
| `password_reset_token` | `id UUID PK`, `user_id UUID`, `token_hash`, `expires_at`, `used_at` | Token hash unique; single-use enforced transactionally |
| `role` | `id UUID PK`, `name` | Unique role name |
| `user_role` | `user_id UUID`, `role_id UUID` | Composite primary key |

## 9.3 Profile Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `user_profile` | `user_id UUID PK`, `display_name`, `bio`, `avatar_media_id UUID`, `cover_media_id UUID`, `created_at`, `updated_at` | Index display name if profile search is enabled |
| `privacy_settings` | `user_id UUID PK`, `account_visibility`, `message_permission`, `show_activity`, `updated_at` | Check supported enum-like values |

`user_id` is the Auth Service's account identifier. It is not a cross-database foreign key.

## 9.4 Social Graph Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `friend_request` | `id UUID PK`, `sender_id UUID`, `recipient_id UUID`, `status`, `created_at`, `responded_at` | No self-request; at most one pending unordered pair; indexes by recipient/status and sender/status |
| `friendship` | `id UUID PK`, `user_low_id UUID`, `user_high_id UUID`, `created_at` | `user_low_id < user_high_id`; unique pair; no self-friendship |
| `follow_relationship` | `id UUID PK`, `follower_id UUID`, `followee_id UUID`, `status`, `created_at`, `updated_at` | Unique pair; no self-follow; index followee/status and follower/status |
| `user_block` | `blocker_id UUID`, `blocked_id UUID`, `created_at` | Composite primary key; no self-block |

## 9.5 Media Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `media_asset` | `id UUID PK`, `owner_id UUID`, `object_key`, `mime_type`, `size_bytes`, `width`, `height`, `checksum`, `status`, `created_at` | Unique object key; positive size; indexes owner/status |
| `media_upload` | `id UUID PK`, `media_id UUID`, `upload_expires_at`, `completed_at`, `status` | Index status and expiry for cleanup |

## 9.6 Content Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `post` | `id UUID PK`, `author_id UUID`, `group_id UUID NULL`, `body`, `audience`, `status`, `comments_enabled`, `created_at`, `updated_at` | Index author/created time; check audience/status |
| `post_media` | `id UUID PK`, `post_id UUID`, `media_id UUID`, `position` | Unique post/position; unique post/media |
| `comment` | `id UUID PK`, `post_id UUID`, `author_id UUID`, `parent_comment_id UUID NULL`, `body`, `status`, `created_at`, `updated_at` | Index post/created time; parent is local to comment table |
| `reaction` | `id UUID PK`, `post_id UUID`, `user_id UUID`, `reaction_type`, `created_at` | Unique post/user; index post ID |
| `post_share` | `id UUID PK`, `original_post_id UUID`, `user_id UUID`, `message`, `created_at` | Index original post and user |
| `content_report` | `id UUID PK`, `reporter_id UUID`, `resource_type`, `resource_id UUID`, `reason`, `status`, `created_at` | Index status and creation time |

`media_id`, `author_id`, `group_id` and `user_id` values are identifiers owned by other services. Content Service must validate cross-service permissions through an API or trusted projection.

## 9.7 Feed Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `feed_entry` | `id UUID PK`, `owner_user_id UUID`, `post_id UUID`, `author_id UUID`, `post_created_at`, `inserted_at` | Unique owner/post; index owner/post_created_at/entry ID |
| `feed_checkpoint` | `owner_user_id UUID PK`, `last_processed_event_at`, `updated_at` | Supports projection monitoring and replay |

## 9.8 Story Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `story` | `id UUID PK`, `owner_id UUID`, `media_id UUID`, `caption`, `audience`, `status`, `created_at`, `expires_at` | Index owner/created time and expiry; check expiry after creation |
| `story_view` | `id UUID PK`, `story_id UUID`, `viewer_id UUID`, `viewed_at` | Unique story/viewer if only first view is recorded; index story/viewed time |

## 9.9 Messaging Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `conversation` | `id UUID PK`, `type`, `created_at`, `updated_at` | Type constrained to supported values |
| `conversation_member` | `conversation_id UUID`, `user_id UUID`, `joined_at`, `last_read_at` | Composite primary key; index user ID |
| `message` | `id UUID PK`, `conversation_id UUID`, `sender_id UUID`, `body`, `created_at`, `edited_at`, `deleted_at` | Index conversation/created time; validate sender membership |

For one-to-one conversations, use a deterministic participant-pair representation or a separate unique conversation-key field to prevent duplicate conversations for the same pair when product rules require one canonical conversation.

## 9.10 Notification Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `notification` | `id UUID PK`, `recipient_id UUID`, `actor_id UUID NULL`, `type`, `resource_id UUID NULL`, `is_read`, `created_at` | Index recipient/created time and recipient/read state |
| `notification_preference` | `user_id UUID`, `category`, `enabled` | Composite primary key |
| `processed_event` | `event_id UUID PK`, `processed_at` | Deduplicates event consumption |

## 9.11 Group Service logical schema

| Table | Important columns | Constraints / indexes |
|---|---|---|
| `social_group` | `id UUID PK`, `creator_id UUID`, `name`, `description`, `visibility`, `membership_policy`, `created_at`, `updated_at` | Index visibility/name for discovery |
| `group_membership` | `id UUID PK`, `group_id UUID`, `user_id UUID`, `role`, `status`, `created_at` | Unique group/user; indexes group/status and user/status |
| `group_invitation` | `id UUID PK`, `group_id UUID`, `inviter_id UUID`, `invitee_id UUID`, `status`, `created_at`, `expires_at` | Index invitee/status |

Group posts are stored by Content Service with a `group_id` reference. Group Service owns membership and group authorization; Content Service must check membership or a valid permission projection before accepting or returning group content.

## 9.12 Logical relationship overview

```mermaid
erDiagram
    AUTH_USER ||--o{ REFRESH_SESSION : owns
    AUTH_USER ||--o| USER_PROFILE : has
    AUTH_USER ||--o| PRIVACY_SETTINGS : configures
    POST ||--o{ POST_MEDIA : contains
    POST ||--o{ COMMENT : receives
    POST ||--o{ REACTION : receives
    CONVERSATION ||--o{ CONVERSATION_MEMBER : contains
    CONVERSATION ||--o{ MESSAGE : contains
    STORY ||--o{ STORY_VIEW : tracks
    SOCIAL_GROUP ||--o{ GROUP_MEMBERSHIP : has
```

This is a logical cross-domain view. The diagram does not imply that the represented tables reside in one database or share cross-service foreign keys.

---

# 10. API design

## 10.1 API conventions

- Base path: `/api/v1`.
- Format: JSON over HTTPS.
- Authentication: bearer access token for protected APIs.
- Identifiers: UUID strings.
- Timestamps: ISO 8601 UTC.
- Pagination: cursor-based for feeds, messages and other large collections.
- Validation: return structured field errors for invalid input.
- Idempotency: support an idempotency key for operations where client retries could create duplicate resources, where appropriate.

## 10.2 Initial endpoint catalogue

| Service | Method | Endpoint | Purpose |
|---|---|---|---|
| Auth | POST | `/api/v1/auth/register` | Register account |
| Auth | POST | `/api/v1/auth/login` | Authenticate |
| Auth | POST | `/api/v1/auth/refresh` | Refresh session |
| Auth | POST | `/api/v1/auth/logout` | Revoke session |
| Auth | POST | `/api/v1/auth/password/forgot` | Start password reset |
| Auth | POST | `/api/v1/auth/password/reset` | Complete password reset |
| Profile | GET | `/api/v1/users/{userId}` | Retrieve permitted profile |
| Profile | PATCH | `/api/v1/me/profile` | Update own profile |
| Profile | PATCH | `/api/v1/me/privacy` | Update privacy settings |
| Social Graph | POST | `/api/v1/users/{userId}/friend-requests` | Send friend request |
| Social Graph | GET | `/api/v1/me/friend-requests` | List incoming/outgoing requests |
| Social Graph | POST | `/api/v1/friend-requests/{requestId}/accept` | Accept request |
| Social Graph | POST | `/api/v1/friend-requests/{requestId}/reject` | Reject request |
| Social Graph | DELETE | `/api/v1/friend-requests/{requestId}` | Cancel request |
| Social Graph | PUT | `/api/v1/users/{userId}/follow` | Follow or request to follow |
| Social Graph | DELETE | `/api/v1/users/{userId}/follow` | Unfollow/cancel request |
| Social Graph | PUT | `/api/v1/users/{userId}/block` | Block user |
| Social Graph | DELETE | `/api/v1/users/{userId}/block` | Unblock user |
| Media | POST | `/api/v1/media/uploads` | Initialize upload |
| Media | POST | `/api/v1/media/uploads/{uploadId}/complete` | Complete and validate upload |
| Media | GET | `/api/v1/media/{mediaId}` | Retrieve permitted media metadata/access information |
| Content | POST | `/api/v1/posts` | Create post |
| Content | GET | `/api/v1/posts/{postId}` | Retrieve authorized post |
| Content | PATCH | `/api/v1/posts/{postId}` | Edit own post |
| Content | DELETE | `/api/v1/posts/{postId}` | Delete own post |
| Content | PUT | `/api/v1/posts/{postId}/reactions/me` | Create/update own reaction |
| Content | DELETE | `/api/v1/posts/{postId}/reactions/me` | Remove own reaction |
| Content | POST | `/api/v1/posts/{postId}/comments` | Add comment |
| Content | PATCH | `/api/v1/comments/{commentId}` | Edit own comment |
| Content | DELETE | `/api/v1/comments/{commentId}` | Delete own comment |
| Content | POST | `/api/v1/posts/{postId}/shares` | Share post |
| Feed | GET | `/api/v1/feed?limit={n}&cursor={cursor}` | Retrieve feed page |
| Story | POST | `/api/v1/stories` | Publish story |
| Story | GET | `/api/v1/stories/feed` | Retrieve active story feed |
| Story | POST | `/api/v1/stories/{storyId}/views` | Record story view |
| Messaging | GET | `/api/v1/conversations` | List conversations |
| Messaging | POST | `/api/v1/conversations` | Create or retrieve one-to-one conversation |
| Messaging | GET | `/api/v1/conversations/{conversationId}/messages` | Retrieve message page |
| Messaging | POST | `/api/v1/conversations/{conversationId}/messages` | Send message |
| Notification | GET | `/api/v1/notifications` | List notifications |
| Notification | PATCH | `/api/v1/notifications/{notificationId}/read` | Mark notification read |
| Notification | GET | `/api/v1/notifications/unread-count` | Retrieve unread count |
| Group | POST | `/api/v1/groups` | Create group |
| Group | GET | `/api/v1/groups/{groupId}` | Retrieve permitted group details |
| Group | POST | `/api/v1/groups/{groupId}/join-requests` | Request group membership |
| Group | POST | `/api/v1/groups/{groupId}/members/{userId}/approve` | Approve membership |
| Group | DELETE | `/api/v1/groups/{groupId}/members/{userId}` | Remove member |

This catalogue is an initial contract outline. Each endpoint requires a detailed OpenAPI specification with request schemas, response schemas, authorization requirements, status codes and error definitions before implementation is complete.

## 10.3 Example — create post

**Request:** `POST /api/v1/posts`

```json
{
  "body": "My first post on MindConnect!",
  "audience": "FRIENDS",
  "mediaIds": [
    "0d79ab4a-b21a-4e29-8fc1-920dcf7dd8a1"
  ]
}
```

**Illustrative response — HTTP 201 Created:**

```json
{
  "id": "c54d2b2d-4c3b-4c9a-bf88-0d23c5d3e8a8",
  "authorId": "bca2c5d4-779f-4b0c-b7e8-fb13f3bbd5cd",
  "body": "My first post on MindConnect!",
  "audience": "FRIENDS",
  "media": [
    {
      "id": "0d79ab4a-b21a-4e29-8fc1-920dcf7dd8a1"
    }
  ],
  "createdAt": "2026-12-18T14:00:00Z"
}
```

Content Service must verify that each referenced media asset belongs to the requesting user and is in `READY` state. It must also validate the audience value and any applicable post limits.

## 10.4 Standard error response

```json
{
  "code": "POST_NOT_FOUND",
  "message": "The requested post does not exist.",
  "traceId": "example-trace-id",
  "timestamp": "2026-12-18T14:00:00Z",
  "details": []
}
```

## 10.5 HTTP status conventions

| Status | Meaning |
|---|---|
| 200 | Request succeeded |
| 201 | Resource created |
| 202 | Request accepted for asynchronous processing |
| 204 | Request succeeded with no response body |
| 400 | Invalid request or validation failure |
| 401 | Authentication missing or invalid |
| 403 | Authenticated caller lacks permission |
| 404 | Resource not found or intentionally concealed under the privacy policy |
| 409 | Duplicate or conflicting operation |
| 413 | Upload exceeds configured size limit |
| 415 | Unsupported media type |
| 429 | Rate limit exceeded |
| 500 | Unexpected internal error |
| 503 | Required dependency temporarily unavailable |

## 10.6 Pagination

Example request:

`GET /api/v1/feed?limit=20&cursor=eyJ...`

Example response:

```json
{
  "items": [],
  "nextCursor": "eyJ...",
  "hasMore": true
}
```

Cursors should be opaque to clients and based on stable ordering fields, such as creation time plus a unique identifier. The server must enforce a maximum page size.

---

# 11. Event-driven integration

## 11.1 Initial domain event catalogue

| Event | Producer | Primary consumers |
|---|---|---|
| `UserRegistered` | Auth Service | Profile Service |
| `UserDeactivated` | Auth Service | Profile, Social Graph, Feed, Messaging |
| `ProfilePrivacyChanged` | Profile Service | Social Graph, Feed, Notification |
| `FriendRequestCreated` | Social Graph Service | Notification Service |
| `FriendshipEstablished` | Social Graph Service | Feed, Notification |
| `FriendshipRemoved` | Social Graph Service | Feed, Messaging |
| `FollowAccepted` | Social Graph Service | Feed, Notification |
| `FollowRemoved` | Social Graph Service | Feed |
| `UserBlocked` | Social Graph Service | Feed, Messaging, Notification |
| `MediaReady` | Media Service | Content, Story |
| `MediaRejected` | Media Service | Content, Story |
| `PostPublished` | Content Service | Feed, Notification |
| `PostUpdated` | Content Service | Feed |
| `PostDeleted` | Content Service | Feed |
| `PostLiked` | Content Service | Notification |
| `CommentCreated` | Content Service | Notification |
| `StoryPublished` | Story Service | Notification |
| `StoryExpired` | Story Service | Feed/cleanup consumers if needed |
| `MessageSent` | Messaging Service | Notification Service |
| `GroupMembershipChanged` | Group Service | Feed, Notification, Content authorization projections |

Event names and consumers may be refined as implementation details become clearer. Avoid publishing private message bodies or unnecessary personal information to general-purpose event topics.

## 11.2 Event envelope

All domain events should use a common envelope:

```json
{
  "eventId": "uuid",
  "eventType": "PostPublished",
  "schemaVersion": 1,
  "producer": "content-service",
  "aggregateId": "post-uuid",
  "occurredAt": "2026-12-18T14:00:00Z",
  "correlationId": "request-uuid",
  "payload": {
    "postId": "post-uuid",
    "authorId": "user-uuid",
    "audience": "FRIENDS"
  }
}
```

The IDs and timestamp in this example are illustrative.

## 11.3 Reliability requirements

- Use a transactional outbox for critical events.
- Configure durable exchanges and queues where persistence is required.
- Use publisher confirms and appropriate message acknowledgements.
- Make consumers idempotent using `eventId` or an equivalent business key.
- Retry transient failures with bounded backoff.
- Send repeatedly failing messages to a dead-letter queue.
- Version event schemas and maintain backward-compatible changes where possible.
- Include correlation IDs in logs and event metadata.

## 11.4 Example post-publication sequence

```mermaid
sequenceDiagram
    actor User
    participant UI as Angular
    participant GW as API Gateway
    participant MS as Media Service
    participant OBJ as MinIO
    participant CS as Content Service
    participant DB as Content PostgreSQL
    participant MQ as RabbitMQ
    participant FS as Feed Service
    participant NS as Notification Service

    User->>UI: Select image and enter caption
    UI->>GW: Initialize upload
    GW->>MS: Create upload session
    MS-->>UI: Upload target and media ID
    UI->>OBJ: Upload image
    UI->>GW: Complete upload
    GW->>MS: Validate uploaded object
    MS-->>UI: Media READY
    UI->>GW: POST /posts
    GW->>CS: Create post
    CS->>MS: Verify media owner and status
    MS-->>CS: Media valid
    CS->>DB: Save post and outbox event
    DB-->>CS: Commit
    CS-->>UI: 201 Created
    CS->>MQ: Publish PostPublished from outbox
    MQ-->>FS: PostPublished
    MQ-->>NS: PostPublished
    FS->>FS: Update candidate feed entries
    NS->>NS: Create relevant notifications
```

---

# 12. Security and privacy

## 12.1 Authentication

- Use Spring Security for authentication and authorization integration.
- Use short-lived JWT access tokens.
- Use rotating refresh tokens with server-side revocation capability.
- Store refresh-token hashes, not raw refresh tokens.
- Hash passwords using Argon2id or another reviewed password-hashing algorithm configured with appropriate parameters.
- Validate token issuer, audience, signature, expiry and relevant claims.
- Keep signing keys out of source control and rotate them using a documented process.

## 12.2 Browser token handling

Prefer an HttpOnly, Secure and appropriately configured SameSite cookie for refresh-token transport, with CSRF protection for cookie-authenticated state-changing operations. Keep short-lived access tokens in application memory where feasible rather than persisting long-lived credentials in browser local storage. The final approach must be documented and tested against the actual Angular/API Gateway deployment topology.

## 12.3 Authorization

- Apply authorization in the service that owns the requested resource.
- Use roles for platform-level responsibilities such as administrator and moderator.
- Use relationship- and resource-based checks for friends, followers, blocks, post audiences, groups and conversations.
- Verify conversation membership for every message read/write operation.
- Verify media ownership before attaching an asset to a post or story.
- Recheck content visibility when retrieving feed entries.
- Fail closed when authorization cannot be verified for protected resources.

## 12.4 Media security

- Enforce upload size and dimension limits.
- Validate actual file content, not only the supplied extension or MIME type.
- Allow only explicitly supported image formats.
- Generate object keys on the server.
- Use short-lived upload URLs scoped to one object and one operation.
- Keep objects private by default.
- Prevent unauthorized direct access to private media.
- Consider image re-encoding and metadata stripping before publication.
- Scan uploads if the deployment threat model requires it.

## 12.5 Abuse prevention and data protection

- Rate-limit registration, login, password reset, follow requests, comments and messaging operations.
- Validate and safely render user-generated text.
- Prevent spam through configurable limits and moderation tools.
- Do not log passwords, access tokens, refresh tokens or private message bodies.
- Define deletion and retention procedures for accounts, posts, media, messages and audit data.
- Restrict staff access to personal data and record privileged administrative actions.

---

# 13. User interface requirements

## 13.1 Frontend architecture

The Angular application should use feature-based organization, lazy-loaded routes, standalone components and shared UI primitives. Business logic and API orchestration should not be embedded entirely in page components.

Suggested structure:

```text
socialhub-frontend/
└── src/app/
    ├── core/
    │   ├── auth/
    │   ├── guards/
    │   ├── interceptors/
    │   ├── services/
    │   └── websocket/
    ├── shared/
    │   ├── components/
    │   ├── directives/
    │   ├── pipes/
    │   └── models/
    ├── features/
    │   ├── authentication/
    │   ├── feed/
    │   ├── profile/
    │   ├── posts/
    │   ├── stories/
    │   ├── connections/
    │   ├── notifications/
    │   ├── messaging/
    │   ├── groups/
    │   └── moderation/
    ├── layout/
    │   ├── navbar/
    │   ├── sidebar/
    │   └── main-layout/
    └── app.routes.ts
```

## 13.2 Main pages

- Registration, login and password-reset pages.
- Home feed with story strip and post composer.
- User profile and edit-profile pages.
- Friends, followers and follow-request pages.
- Post detail and comment interactions.
- Story viewer and story composer.
- Notifications center.
- Messaging inbox and conversation view.
- Group discovery, details and management pages for Release 2.
- Report review and moderation pages for authorized roles.

## 13.3 Frontend implementation guidance

- Use Angular Router and lazy-loaded feature routes.
- Use Angular Signals for suitable local/shared state and RxJS for asynchronous streams.
- Use Reactive Forms for user input and validation.
- Use HTTP interceptors for request correlation and consistent error handling.
- Use route guards for navigation convenience, but never treat a frontend guard as a security boundary.
- Use reusable components for posts, comments, user cards, stories and notification items.
- Provide loading, empty, error and retry states for asynchronous pages.

---

# 14. Testing and quality assurance

## 14.1 Test levels

| Test level | Tools / approach | Focus |
|---|---|---|
| Unit tests | JUnit 5, Mockito; Angular testing tools | Business rules, validators and components |
| Service integration tests | Spring Boot Test, Testcontainers | Database, repositories and service boundaries |
| API tests | REST Assured or equivalent | HTTP contract, validation, authorization and error codes |
| Event contract tests | Schema validation and consumer tests | Event compatibility and duplicate delivery |
| End-to-end tests | Playwright | Complete user journeys across the browser and services |
| Performance tests | k6 | Feed, login, post retrieval and messaging under load |
| Security tests | OWASP ZAP plus manual tests | Common web risks and authorization bypass attempts |

## 14.2 Mandatory test scenarios

1. Register with valid data; reject duplicate normalized email and username.
2. Reject invalid credentials and revoked/expired refresh tokens.
3. Prevent a user from editing another user's profile or post.
4. Verify friend request lifecycle and duplicate-request prevention.
5. Verify private-account follow approval.
6. Verify block behavior across profiles, feed, posts and messaging.
7. Verify every post audience for public and private accounts.
8. Verify that a reshare cannot widen the original audience.
9. Reject media owned by another user or not in `READY` state.
10. Verify reaction uniqueness and comment ownership.
11. Verify feed cursor stability and authorization filtering.
12. Verify story expiry at and after 24 hours.
13. Verify that duplicate RabbitMQ events do not create duplicate notifications or feed entries.
14. Verify that conversation non-members cannot retrieve or send messages.
15. Verify group membership permissions when Release 2 is implemented.

## 14.3 Definition of done

A feature is complete when its requirements are implemented, authorization rules are tested, migrations are included, API/event contracts are documented, automated tests pass, logs are usable for diagnosis and the relevant user journey works in the integrated environment.

---

# 15. Deployment and operations

## 15.1 Repository structure

A monorepo is recommended for the initial portfolio project. Services remain independently buildable and deployable even though their source code is stored together.

```text
socialhub/
├── frontend/
│   └── socialhub-web/
├── backend/
│   ├── api-gateway/
│   ├── auth-service/
│   ├── profile-service/
│   ├── social-graph-service/
│   ├── media-service/
│   ├── content-service/
│   ├── feed-service/
│   ├── story-service/
│   ├── messaging-service/
│   ├── notification-service/
│   └── group-service/
├── infrastructure/
│   ├── docker/
│   ├── postgres/
│   ├── rabbitmq/
│   ├── minio/
│   └── monitoring/
├── docs/
│   ├── srs/
│   ├── architecture/
│   ├── uml/
│   ├── database/
│   ├── api/
│   └── adr/
├── tests/
│   ├── integration/
│   └── e2e/
├── docker-compose.yml
└── README.md
```

## 15.2 Local infrastructure

Docker Compose should provision:

- PostgreSQL with separate service databases and credentials.
- RabbitMQ with management interface enabled only for development or protected operations.
- MinIO with a development bucket and non-production credentials.
- The API Gateway and backend services.
- Optional observability tools as the project matures.

One local PostgreSQL server hosting separate databases is sufficient for development. This preserves logical ownership without requiring ten physical database servers.

## 15.3 Observability

- Use structured logs.
- Propagate request and correlation IDs across gateway, services and events.
- Expose readiness and liveness endpoints.
- Record service latency, error rates, queue depth and consumer failures.
- Consider Prometheus and Grafana for metrics visualization.
- Avoid logging secrets or private message content.

## 15.4 CI/CD

A basic GitHub Actions pipeline should:

1. Compile and lint changed services.
2. Run unit tests.
3. Run service integration tests where practical.
4. Build Docker images.
5. Run API/contract checks.
6. Publish versioned artifacts only after required checks pass.
7. Deploy to a development environment after an approved workflow.

---

# 16. Risks and mitigations

| Risk | Impact | Mitigation |
|---|---|---|
| Microservice complexity | Slow development and difficult debugging | Keep boundaries explicit, standardize service templates and implement vertical slices |
| Cross-service data inconsistency | Stale or incomplete user experience | Outbox pattern, idempotent consumers, retries and reconciliation |
| Duplicate event delivery | Duplicate feed entries or notifications | Event ID deduplication and unique business constraints |
| Privacy leak through feed projection | Unauthorized content disclosure | Re-authorize candidate posts before returning content; fail closed |
| Stale relationship projection | Old permissions may remain in downstream services | Invalidate/update projections on relationship events; check current authority for protected reads |
| Media upload abuse | Storage cost or malicious files | Size limits, content inspection, private buckets and short-lived upload URLs |
| Service dependency outage | Partial feature failure | Timeouts, bounded retries, circuit breakers and graceful degradation |
| Large feed fan-out | High write volume for popular accounts | Start with a simple projection; later consider hybrid fan-out |
| Difficult local environment | Onboarding and test friction | Docker Compose, scripts, sample environment file and setup guide |
| Scope expansion | Project may not reach a finished state | Freeze Release 1 scope; defer groups and advanced features to Release 2 |

---

# 17. Implementation roadmap

## Phase 0 — Requirements and architecture baseline

- Review and approve this SRS.
- Confirm service boundaries and business rules.
- Complete detailed use-case flows and domain models.
- Create API and event contract drafts.
- Record major decisions in ADRs.

**Exit criteria:** The team can explain the product scope, core business rules, service ownership and main workflows.

## Phase 1 — Infrastructure and foundations

- Create the monorepo and service templates.
- Initialize Angular and Spring Boot projects.
- Configure Docker Compose and PostgreSQL databases.
- Configure RabbitMQ and MinIO.
- Implement API Gateway routing.
- Add health checks, structured logging and Flyway migrations.

**Exit criteria:** All service skeletons build and the local infrastructure starts from documented commands.

## Phase 2 — Identity and relationships

- Implement Auth Service.
- Implement Profile Service.
- Implement Social Graph Service.
- Implement JWT validation and service authorization.
- Implement public/private profiles, friend requests, following and blocking.

**Exit criteria:** A user can register, sign in, manage a profile and create/manage relationships with another user.

## Phase 3 — Media and content

- Implement Media Service and MinIO workflow.
- Implement Content Service.
- Implement image posts, audience settings, reactions, comments and shares.
- Implement privacy checks and reporting.

**Exit criteria:** Users can publish and interact with image/text posts without bypassing visibility rules.

## Phase 4 — Feed and stories

- Implement Feed Service and event-driven candidate projections.
- Implement cursor pagination and authorization filtering.
- Implement Story Service, views and expiry.

**Exit criteria:** Eligible users receive a stable chronological feed and can publish/view stories with correct expiry.

## Phase 5 — Notifications and messaging

- Implement Notification Service.
- Implement Messaging Service and WebSocket delivery.
- Implement conversation history and read state.
- Add event deduplication and retry handling.

**Exit criteria:** Users can receive relevant notifications and exchange persisted real-time messages.

## Phase 6 — Communities

- Implement Group Service.
- Implement group visibility, membership, roles and join requests.
- Integrate group posts with Content Service.

**Exit criteria:** Group permissions are enforced by both Group and Content workflows.

## Phase 7 — Quality and release

- Complete integration and end-to-end testing.
- Run performance and security tests.
- Add CI/CD and deployment documentation.
- Add monitoring and backup/restore procedures.
- Prepare architecture diagrams and a portfolio README.

**Exit criteria:** A reviewer can run the project, follow its documentation, exercise core use cases and inspect meaningful test evidence.

---

# 18. Acceptance criteria and open decisions

## 18.1 Release 1 acceptance checklist

- [ ] Registration, login, logout and refresh-token lifecycle work.
- [ ] Profile management and account privacy work.
- [ ] Friend requests and mutual friendship work.
- [ ] Following and private-account follow requests work.
- [ ] Blocking is enforced across relevant services.
- [ ] Text and image posts can be created, edited and deleted.
- [ ] Post audiences are correctly enforced.
- [ ] Likes/reactions, comments and shares respect permissions.
- [ ] Feed pagination works and protected content is re-authorized.
- [ ] Image stories expire after 24 hours.
- [ ] Notifications are deduplicated.
- [ ] One-to-one messages are persisted and delivered in real time.
- [ ] Reporting and basic moderation work.
- [ ] Docker Compose can start the documented local environment.
- [ ] Automated tests cover the mandatory scenarios in Section 14.2.

## 18.2 Open decisions to confirm before production implementation

The following details are intentionally left configurable or require a product decision:

1. Whether email verification is mandatory before account use or only before selected actions.
2. Exact password, username, caption, comment and image-size limits.
3. Whether a friend can message another friend without also being a follower.
4. Whether one-to-one conversations are unique per participant pair or multiple conversations are allowed.
5. Whether story viewers can replay a story and whether repeated views are counted.
6. Exact data retention and account-deletion policy, including message and audit retention.
7. Whether public-profile visitors may view any content without signing in.
8. Exact moderation roles, report categories and appeal process.
9. Whether group posts support all post audiences or only group membership visibility.
10. Deployment target and production object-storage provider.

These decisions do not prevent the initial architectural baseline from being used, but they should be resolved before the affected features are considered complete.

---

# 19. Glossary

| Term | Meaning |
|---|---|
| Account privacy | Rule determining which users can access profile and account content |
| Audience | Visibility setting attached to an individual post or story |
| Bounded context | A domain boundary within which a model and its rules have a clear meaning |
| Cursor pagination | Pagination using an opaque continuation token based on stable ordering fields |
| Domain event | A record that a meaningful business fact has occurred |
| Eventual consistency | A model in which separate service data projections may become consistent after asynchronous processing |
| Fan-out on write | Creating feed entries for recipients when a post is published |
| Fan-out on read | Finding relevant content when a user requests a feed |
| Idempotency | The property that repeated processing has the same business effect as processing once |
| Object storage | Storage for files addressed by object keys rather than relational rows |
| Resource-level authorization | Permission check based on the particular resource being accessed |
| Transactional outbox | Local transaction pattern that reliably records an event for later publication |

---

**End of document**  
**Document status:** Draft baseline — ready for technical review and iterative refinement.
