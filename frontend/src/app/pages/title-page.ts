import { Component, inject, input, signal } from '@angular/core';
import { toObservable, toSignal } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { catchError, map, of, startWith, switchMap } from 'rxjs';
import { describeError } from '../core/api-error';
import { AuthService } from '../core/auth.service';
import { CatalogService } from '../core/catalog.service';
import { Episode, TitleDetail } from '../core/models';
import { DurationPipe } from '../shared/duration.pipe';
import { HlsPlayer } from '../shared/hls-player';

type State = { status: 'loading' } | { status: 'error'; message: string } | { status: 'ok'; title: TitleDetail };

@Component({
  selector: 'app-title-page',
  imports: [HlsPlayer, DurationPipe, RouterLink],
  template: `
    @switch (state().status) {
      @case ('loading') {
        <div class="text-secondary">Loading…</div>
      }
      @case ('error') {
        <div class="alert alert-warning">{{ errorMessage() }}</div>
        <a routerLink="/">Back to browse</a>
      }
      @case ('ok') {
        @let t = title()!;
        @if (manifest()) {
          <app-hls-player class="d-block mb-4" [src]="manifest()!" (progress)="onProgress($event)" />
        }
        <div class="row g-4">
          <div class="col-md-3">
            <img class="img-fluid rounded" [src]="t.posterUrl" [alt]="t.name" />
          </div>
          <div class="col-md-9">
            <h1 class="h2">{{ t.name }}</h1>
            <p class="text-secondary">
              {{ t.releaseYear }} · {{ t.maturityRating }} · {{ t.category?.name }}
            </p>
            <p>{{ t.description }}</p>
            @if (playError()) {
              <div class="alert alert-danger">{{ playError() }}</div>
            }
            <ul class="list-group">
              @for (e of t.episodes; track e.id) {
                <li class="list-group-item d-flex align-items-center gap-3">
                  <button class="btn btn-sm btn-primary" (click)="play(e)" [disabled]="starting() === e.id">
                    {{ starting() === e.id ? '…' : '▶ Play' }}
                  </button>
                  <span class="me-auto">
                    @if (t.type === 'SERIES') {
                      <span class="text-secondary">S{{ e.seasonNumber }}E{{ e.episodeNumber }} · </span>
                    }
                    {{ e.name }}
                  </span>
                  <span class="text-secondary small">{{ e.durationSeconds | duration }}</span>
                </li>
              }
            </ul>
          </div>
        </div>
      }
    }
  `,
})
export class TitlePage {
  private readonly catalog = inject(CatalogService);
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);

  /** Bound from the route param via withComponentInputBinding(). */
  readonly slug = input.required<string>();

  readonly manifest = signal<string | null>(null);
  readonly playError = signal<string | null>(null);
  readonly starting = signal<number | null>(null);
  private playingEpisode: number | null = null;

  readonly state = toSignal(
    toObservable(this.slug).pipe(
      switchMap((slug) =>
        this.catalog.title(slug).pipe(
          map((title): State => ({ status: 'ok', title })),
          catchError((err) => of<State>({ status: 'error', message: describeError(err) })),
          startWith<State>({ status: 'loading' }),
        ),
      ),
    ),
    { initialValue: { status: 'loading' } as State },
  );

  title(): TitleDetail | null {
    const s = this.state();
    return s.status === 'ok' ? s.title : null;
  }

  errorMessage(): string {
    const s = this.state();
    return s.status === 'error' ? s.message : '';
  }

  play(episode: Episode): void {
    if (!this.auth.token()) {
      this.router.navigate(['/login'], { queryParams: { next: this.router.url } });
      return;
    }
    this.starting.set(episode.id);
    this.playError.set(null);
    this.catalog.playback(episode.id).subscribe({
      next: (p) => {
        this.manifest.set(p.manifestUrl);
        this.playingEpisode = episode.id;
        this.starting.set(null);
        window.scrollTo({ top: 0, behavior: 'smooth' });
      },
      error: (err) => {
        this.playError.set(describeError(err));
        this.starting.set(null);
      },
    });
  }

  /** Best effort: a dropped heartbeat only costs a few seconds of resume position. */
  onProgress(positionSeconds: number): void {
    if (this.playingEpisode === null) return;
    this.catalog.reportProgress(this.playingEpisode, positionSeconds).subscribe({ error: () => undefined });
  }
}
