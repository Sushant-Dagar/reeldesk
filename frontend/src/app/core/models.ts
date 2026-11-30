export type Role = 'ADMIN' | 'EDITOR' | 'VIEWER';
export type TitleType = 'MOVIE' | 'SERIES';
export type TitleStatus = 'DRAFT' | 'PUBLISHED' | 'ARCHIVED';

export interface User {
  id: number;
  email: string;
  displayName: string;
  role: Role;
}

export interface AuthResponse {
  token: string;
  expiresAt: string;
  user: User;
}

export interface Category {
  id: number;
  name: string;
  slug: string;
}

export interface TitleSummary {
  id: number;
  slug: string;
  name: string;
  type: TitleType;
  status: TitleStatus;
  releaseYear: number | null;
  maturityRating: string | null;
  posterUrl: string | null;
  categoryName: string | null;
}

export interface Episode {
  id: number;
  seasonNumber: number;
  episodeNumber: number;
  name: string;
  durationSeconds: number;
}

export interface TitleDetail extends Omit<TitleSummary, 'categoryName'> {
  description: string | null;
  category: Category | null;
  episodes: Episode[];
  version: number;
  publishedAt: string | null;
  updatedAt: string;
}

export interface TitleRequest {
  name: string;
  description: string | null;
  type: TitleType;
  releaseYear: number | null;
  maturityRating: string | null;
  posterUrl: string | null;
  categoryId: number | null;
  version?: number;
}

export interface EpisodeRequest {
  seasonNumber: number;
  episodeNumber: number;
  name: string;
  durationSeconds: number;
  streamPath: string;
}

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Playback {
  episodeId: number;
  manifestUrl: string;
  expiresAt: string;
}

export interface DashboardStats {
  totalTitles: number;
  published: number;
  drafts: number;
  archived: number;
  episodes: number;
  users: number;
}

export const MATURITY_RATINGS = ['U', 'U/A 7+', 'U/A 13+', 'U/A 16+', 'A'] as const;

export interface ContinueWatchingItem {
  episodeId: number;
  episodeName: string;
  seasonNumber: number;
  episodeNumber: number;
  titleSlug: string;
  titleName: string;
  posterUrl: string;
  positionSeconds: number;
  durationSeconds: number;
  percentWatched: number;
  lastWatchedAt: string;
}

export interface ContinueWatching {
  items: ContinueWatchingItem[];
  /** true when the analytics service was unavailable and the row may be incomplete */
  degraded: boolean;
}
