export type AccountVisibility = 'PUBLIC' | 'PRIVATE';
export type MessagePermission = 'EVERYONE' | 'FOLLOWERS' | 'NOBODY';
export type FriendRequestStatus = 'PENDING' | 'ACCEPTED' | 'REJECTED' | 'CANCELLED';
export type FollowStatus = 'PENDING' | 'ACTIVE';

export interface UserSummary {
  id: string;
  email: string;
  username: string;
  status: string;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: UserSummary;
}

export interface RegisterRequest {
  email: string;
  username: string;
  password: string;
}

export interface LoginRequest {
  identifier: string;
  password: string;
}

export interface PublicProfile {
  userId: string;
  displayName: string;
  bio: string | null;
  avatarMediaId: string | null;
  coverMediaId: string | null;
  accountVisibility: AccountVisibility;
  restricted: boolean;
  online?: boolean | null;
  lastSeenAt?: string | null;
}

export interface MyProfile {
  userId: string;
  displayName: string;
  bio: string | null;
  avatarMediaId: string | null;
  coverMediaId: string | null;
  accountVisibility: AccountVisibility;
  messagePermission: MessagePermission;
  showActivity: boolean;
  createdAt: string;
  updatedAt: string;
  username: string;
  email: string;
}

export interface UpdateProfileRequest {
  displayName?: string;
  bio?: string;
  avatarMediaId?: string;
  coverMediaId?: string;
}

export interface PrivacySettings {
  accountVisibility: AccountVisibility;
  messagePermission: MessagePermission;
  showActivity: boolean;
  updatedAt: string;
}

export interface UpdatePrivacyRequest {
  accountVisibility?: AccountVisibility;
  messagePermission?: MessagePermission;
  showActivity?: boolean;
}

export interface FriendRequest {
  id: string;
  senderId: string;
  recipientId: string;
  status: FriendRequestStatus;
  createdAt: string;
  respondedAt: string | null;
}

export interface Friendship {
  id: string;
  userId: string;
  createdAt: string;
}

export interface FollowRelationship {
  id: string;
  followerId: string;
  followeeId: string;
  status: FollowStatus;
  createdAt: string;
  updatedAt: string;
}

export interface FollowRequest {
  id: string;
  followerId: string;
  createdAt: string;
}

export interface Connection {
  userId: string;
  since: string;
}

export interface ListResponse<T> {
  items: T[];
}

export interface PageResponse<T> {
  items: T[];
  nextCursor: string | null;
  hasMore: boolean;
}

export type Audience = 'PUBLIC' | 'FRIENDS' | 'FOLLOWERS' | 'ONLY_ME';
export type PostStatus = 'PUBLISHED' | 'HIDDEN' | 'REMOVED';
export type ReactionType = 'LIKE' | 'LOVE' | 'HAHA' | 'WOW' | 'SAD' | 'ANGRY';
export type ReportResourceType = 'POST' | 'COMMENT';
export type ReportStatus = 'OPEN' | 'REVIEWING' | 'RESOLVED' | 'DISMISSED';

export interface CreateUploadRequest {
  contentType: string;
  sizeBytes: number;
}

export interface UploadInitResponse {
  uploadId: string;
  mediaId: string;
  uploadUrl: string;
  method: string;
  headers: Record<string, string>;
  expiresAt: string;
}

export interface MediaAsset {
  id: string;
  ownerId: string;
  mimeType: string | null;
  sizeBytes: number | null;
  width: number | null;
  height: number | null;
  checksum: string | null;
  status: 'PENDING' | 'READY' | 'REJECTED';
  createdAt: string;
  url: string | null;
}

export interface AuthorSummary {
  userId: string;
  displayName: string;
  accountVisibility: AccountVisibility;
}

export interface PostMedia {
  id: string;
  mimeType: string | null;
  sizeBytes: number | null;
  width: number | null;
  height: number | null;
  url: string | null;
}

export interface CommentItem {
  id: string;
  postId: string;
  authorId: string;
  parentCommentId: string | null;
  body: string;
  createdAt: string;
  updatedAt: string;
  edited: boolean;
  viewerIsAuthor: boolean;
}

export interface PostItem {
  id: string;
  authorId: string;
  author: AuthorSummary;
  body: string | null;
  audience: Audience;
  status: PostStatus;
  commentsEnabled: boolean;
  media: PostMedia[];
  reactionCounts: Record<string, number>;
  reactionCount: number;
  commentCount: number;
  shareCount: number;
  viewerReaction: ReactionType | null;
  viewerIsAuthor: boolean;
  comments: CommentItem[];
  createdAt: string;
  updatedAt: string;
}

export interface CreatePostRequest {
  body?: string | null;
  audience: Audience;
  commentsEnabled?: boolean;
  mediaIds?: string[];
}

export interface UpdatePostRequest {
  body?: string | null;
  audience?: Audience;
  commentsEnabled?: boolean;
  mediaIds?: string[];
}

export interface ReactionResponse {
  postId: string;
  userId: string;
  reactionType: ReactionType;
  reactionCounts: Record<string, number>;
  reactionCount: number;
}

export interface ShareResponse {
  id: string;
  originalPostId: string;
  userId: string;
  message: string | null;
  createdAt: string;
}

export interface ReportResponse {
  id: string;
  reporterId: string;
  resourceType: ReportResourceType;
  resourceId: string;
  reason: string;
  status: ReportStatus;
  createdAt: string;
}

export interface CreateStoryRequest {
  mediaId: string;
  caption?: string | null;
  audience: Audience;
}

export interface StoryItem {
  id: string;
  ownerId: string;
  ownerDisplayName: string;
  mediaId: string;
  mediaUrl: string | null;
  caption: string | null;
  audience: Audience;
  viewedByViewer: boolean;
  viewCount: number;
  viewerIsOwner: boolean;
  createdAt: string;
  expiresAt: string;
}

export interface StoryFeedResponse {
  items: StoryItem[];
}

export interface StoryViewResponse {
  storyId: string;
  viewerId: string;
  viewedAt: string;
  viewCount: number;
}

// --- Messaging ---------------------------------------------------------------
export type ConversationType = 'DIRECT' | 'GROUP';

export interface LastMessagePreview {
  id: string;
  senderId: string;
  content: string | null;
  messageType?: string;
  createdAt: string;
}

export interface ConversationSummary {
  id: string;
  type: ConversationType;
  title: string | null;
  updatedAt: string;
  participantIds: string[];
  lastMessage: LastMessagePreview | null;
  unreadCount: number;
}

export interface ConversationResponse {
  id: string;
  type: ConversationType;
  title: string | null;
  createdAt: string;
  updatedAt: string;
  participantIds: string[];
}

export interface MessageItem {
  id: string;
  conversationId: string;
  senderId: string;
  content: string | null;
  messageType: string;
  mediaId: string | null;
  durationSeconds?: number | null;
  createdAt: string;
  editedAt: string | null;
}

export interface MessagePageResponse {
  messages: MessageItem[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface MessageCursorResponse {
  items: MessageItem[];
  nextCursor: string | null;
}

export interface CreateConversationRequest {
  otherUserId: string;
}

export interface SendMessageRequest {
  content?: string | null;
  mediaId?: string | null;
  caption?: string | null;
  durationSeconds?: number | null;
}

export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  code?: string;
  message?: string;
  path?: string;
  correlationId?: string;
  details?: Record<string, string> | string[];
}

// --- Notifications --------------------------------------------------------------
export type NotificationType =
  | 'SYSTEM'
  | 'FRIEND_REQUEST'
  | 'FOLLOW'
  | 'LIKE'
  | 'COMMENT'
  | 'MENTION'
  | 'STORY'
  | 'MESSAGE'
  | 'WELCOME';

export interface Notification {
  id: string;
  type: NotificationType;
  title: string;
  content: string;
  relatedEntityType: string | null;
  relatedEntityId: string | null;
  read: boolean;
  createdAt: string;
  readAt: string | null;
}

export interface NotificationPageResponse {
  content: Notification[];
  empty: boolean;
  first: boolean;
  last: boolean;
  number: number;
  numberOfElements: number;
  pageable: {
    offset: number;
    pageNumber: number;
    pageSize: number;
    paged: boolean;
    sort: { empty: boolean; sorted: boolean; unsorted: boolean };
    unpaged: boolean;
  };
  size: number;
  sort: { empty: boolean; sorted: boolean; unsorted: boolean };
  totalElements: number;
  totalPages: number;
}

export interface UnreadCount {
  count: number;
}

export interface MarkReadRequest {
  read: boolean;
}

// --- WebSocket / STOMP ---------------------------------------------------------
export type WebSocketConnectionState = 'connecting' | 'connected' | 'disconnected' | 'error';

export interface WebSocketMessage {
  id: string;
  conversationId: string;
  senderId: string;
  senderUsername?: string | null;
  senderDisplayName?: string | null;
  senderAvatarMediaId?: string | null;
  content: string | null;
  type: string;
  mediaId?: string | null;
  durationSeconds?: number | null;
  createdAt: string;
  status: 'SENT' | 'DELIVERED' | 'READ' | 'ERROR';
}

export interface MessageAck {
  tempId: string;
  messageId: string | null;
  status: string;
}

export interface TypingIndicator {
  conversationId: string;
  userId: string;
  username: string;
  isTyping: boolean;
}

export interface SendMessageWsRequest {
  conversationId: string;
  content?: string | null;
  tempId: string;
  mediaId?: string | null;
  caption?: string | null;
  durationSeconds?: number | null;
}

export interface MarkReadWsRequest {
  conversationId: string;
  messageId?: string | null;
}

export interface ReadReceipt {
  conversationId: string;
  userId: string;
  messageId: string | null;
  readAt: string;
}

export interface MarkReadWsResponse {
  conversationId: string;
  userId: string;
  count: number;
}

export interface NotificationWsResponse {
  id: string;
  userId: string;
  type: string;
  title: string;
  content: string;
  relatedEntityType: string | null;
  relatedEntityId: string | null;
  read: boolean;
  createdAt: string;
}

export interface MarkNotificationReadWsRequest {
  notificationId: string;
}

export interface MarkNotificationReadWsResponse {
  notificationId: string;
  success: boolean;
  status: string;
}

export interface MarkAllNotificationsReadWsResponse {
  count: number;
}

// --- Search ---------------------------------------------------------------------
export interface UserSearchResponse {
  userId: string;
  displayName: string;
  username: string | null;
  avatarMediaId: string | null;
  accountVisibility: string | null;
  restricted: boolean;
  online: boolean | null;
  lastSeenAt: string | null;
}

export interface UserSearchPageResponse {
  content: UserSearchResponse[];
  empty: boolean;
  first: boolean;
  last: boolean;
  number: number;
  numberOfElements: number;
  pageable: {
    offset: number;
    pageNumber: number;
    pageSize: number;
    paged: boolean;
    sort: { empty: boolean; sorted: boolean; unsorted: boolean };
    unpaged: boolean;
  };
  size: number;
  sort: { empty: boolean; sorted: boolean; unsorted: boolean };
  totalElements: number;
  totalPages: number;
}

export interface PostSearchResponse {
  id: string;
  authorId: string;
  authorDisplayName: string;
  authorAvatarMediaId: string | null;
  bodyPreview: string | null;
  media: PostMedia[];
  audience: string;
  status: string;
  reactionCount: number;
  commentCount: number;
  shareCount: number;
  createdAt: string;
}

export interface PostSearchPageResponse {
  content: PostSearchResponse[];
  empty: boolean;
  first: boolean;
  last: boolean;
  number: number;
  numberOfElements: number;
  pageable: {
    offset: number;
    pageNumber: number;
    pageSize: number;
    paged: boolean;
    sort: { empty: boolean; sorted: boolean; unsorted: boolean };
    unpaged: boolean;
  };
  size: number;
  sort: { empty: boolean; sorted: boolean; unsorted: boolean };
  totalElements: number;
  totalPages: number;
}
