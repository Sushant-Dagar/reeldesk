import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { catchError, combineLatest, debounceTime, distinctUntilChanged, map, of, startWith, switchMap, tap } from 'rxjs';
import { CatalogService } from '../core/catalog.service';
import { Page, TitleSummary } from '../core/models';

@Component({
  selector: 'app-catalog',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="d-flex flex-wrap gap-2 align-items-center mb-4">
      <h1 class="h3 me-auto mb-0">Browse</h1>
      <input class="form-control w-auto" type="search" placeholder="Search titles" [formControl]="search" aria-label="Search titles" />
      <select class="form-select w-auto" [formControl]="category" aria-label="Category">
        <option value="">All categories</option>
        @for (c of categories(); track c.id) {
          <option [value]="c.slug">{{ c.name }}</option>
        }
      </select>
    </div>

    @if (loading()) {
      <div class="text-secondary">Loading…</div>
    } @else if (error()) {
      <div class="alert alert-danger">{{ error() }}</div>
    } @else if (page().content.length === 0) {
      <div class="text-secondary">No titles match your search.</div>
    } @else {
      <div class="row row-cols-2 row-cols-md-4 row-cols-lg-6 g-3">
        @for (t of page().content; track t.id) {
          <div class="col">
            <a class="card h-100 text-decoration-none poster-card" [routerLink]="['/title', t.slug]">
              <img class="card-img-top" [src]="t.posterUrl" [alt]="t.name" loading="lazy" />
              <div class="card-body p-2">
                <div class="fw-semibold small text-truncate">{{ t.name }}</div>
                <div class="text-secondary small">
                  {{ t.releaseYear }} · {{ t.maturityRating }} · {{ t.type === 'SERIES' ? 'Series' : 'Movie' }}
                </div>
              </div>
            </a>
          </div>
        }
      </div>
    }
  `,
})
export class CatalogPage {
  private readonly catalog = inject(CatalogService);

  readonly search = new FormControl('', { nonNullable: true });
  readonly category = new FormControl('', { nonNullable: true });
  readonly loading = signal(true);
  readonly error = signal<string | null>(null);

  readonly categories = toSignal(this.catalog.categories().pipe(catchError(() => of([]))), { initialValue: [] });

  /** Debounced, de-duplicated search; switchMap cancels the in-flight request when the user keeps typing. */
  readonly page = toSignal(
    combineLatest([
      this.search.valueChanges.pipe(startWith(''), debounceTime(300), map((q) => q.trim()), distinctUntilChanged()),
      this.category.valueChanges.pipe(startWith('')),
    ]).pipe(
      tap(() => this.loading.set(true)),
      switchMap(([q, cat]) =>
        this.catalog.titles(q, cat).pipe(
          tap(() => this.error.set(null)),
          catchError(() => {
            this.error.set('Could not load the catalog.');
            return of(EMPTY_PAGE);
          }),
        ),
      ),
      tap(() => this.loading.set(false)),
    ),
    { initialValue: EMPTY_PAGE },
  );
}

const EMPTY_PAGE: Page<TitleSummary> = { content: [], page: 0, size: 0, totalElements: 0, totalPages: 0 };
