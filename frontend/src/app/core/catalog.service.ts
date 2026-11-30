import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Category, ContinueWatching, Page, Playback, TitleDetail, TitleSummary } from './models';

@Injectable({ providedIn: 'root' })
export class CatalogService {
  private readonly http = inject(HttpClient);

  titles(q: string, category: string, page = 0): Observable<Page<TitleSummary>> {
    let params = new HttpParams().set('page', page);
    if (q.trim()) params = params.set('q', q.trim());
    if (category) params = params.set('category', category);
    return this.http.get<Page<TitleSummary>>('/api/public/titles', { params });
  }

  title(slug: string): Observable<TitleDetail> {
    return this.http.get<TitleDetail>(`/api/public/titles/${encodeURIComponent(slug)}`);
  }

  categories(): Observable<Category[]> {
    return this.http.get<Category[]>('/api/public/categories');
  }

  playback(episodeId: number): Observable<Playback> {
    return this.http.get<Playback>(`/api/playback/episodes/${episodeId}`);
  }

  /** Player heartbeat; the API answers 202 and forwards it to Kafka. */
  reportProgress(episodeId: number, positionSeconds: number): Observable<void> {
    return this.http.post<void>(`/api/playback/episodes/${episodeId}/progress`, { positionSeconds });
  }

  continueWatching(limit = 10): Observable<ContinueWatching> {
    return this.http.get<ContinueWatching>('/api/me/continue-watching', { params: { limit } });
  }
}
