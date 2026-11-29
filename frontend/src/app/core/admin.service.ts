import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import {
  Category,
  DashboardStats,
  EpisodeRequest,
  Page,
  TitleDetail,
  TitleRequest,
  TitleStatus,
  TitleSummary,
} from './models';

@Injectable({ providedIn: 'root' })
export class AdminService {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/admin';

  dashboard(): Observable<DashboardStats> {
    return this.http.get<DashboardStats>(`${this.base}/dashboard`);
  }

  titles(status: TitleStatus | '', q: string, page = 0): Observable<Page<TitleSummary>> {
    let params = new HttpParams().set('page', page);
    if (status) params = params.set('status', status);
    if (q.trim()) params = params.set('q', q.trim());
    return this.http.get<Page<TitleSummary>>(`${this.base}/titles`, { params });
  }

  title(id: number): Observable<TitleDetail> {
    return this.http.get<TitleDetail>(`${this.base}/titles/${id}`);
  }

  create(req: TitleRequest): Observable<TitleDetail> {
    return this.http.post<TitleDetail>(`${this.base}/titles`, req);
  }

  update(id: number, req: TitleRequest): Observable<TitleDetail> {
    return this.http.put<TitleDetail>(`${this.base}/titles/${id}`, req);
  }

  publish(id: number): Observable<TitleDetail> {
    return this.http.post<TitleDetail>(`${this.base}/titles/${id}/publish`, {});
  }

  unpublish(id: number): Observable<TitleDetail> {
    return this.http.post<TitleDetail>(`${this.base}/titles/${id}/unpublish`, {});
  }

  remove(id: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/titles/${id}`);
  }

  addEpisode(titleId: number, req: EpisodeRequest): Observable<TitleDetail> {
    return this.http.post<TitleDetail>(`${this.base}/titles/${titleId}/episodes`, req);
  }

  removeEpisode(episodeId: number): Observable<void> {
    return this.http.delete<void>(`${this.base}/episodes/${episodeId}`);
  }

  createCategory(name: string): Observable<Category> {
    return this.http.post<Category>(`${this.base}/categories`, { name });
  }
}
