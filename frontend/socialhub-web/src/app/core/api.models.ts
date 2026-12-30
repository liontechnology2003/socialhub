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

export interface ApiErrorBody {
  timestamp?: string;
  status?: number;
  code?: string;
  message?: string;
  path?: string;
  correlationId?: string;
  details?: Record<string, string>;
}
