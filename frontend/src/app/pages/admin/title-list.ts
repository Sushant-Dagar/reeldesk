import { Component, inject, signal } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { FormControl, ReactiveFormsModule } from '@angular/forms';
import { RouterLink } from '@angular/router';
import { BehaviorSubject, catchError, combineLatest, debounceTime, distinctUntilChanged, of, startWith, switchMap } from 'rxjs';
import { AdminService } from '../../core/admin.service';
import { describeError } from '../../core/api-error';
import { AuthService } from '../../core/auth.service';
import { Page, TitleStatus, TitleSummary } from '../../core/models';

@Component({
  selector: 'app-title-list',
  imports: [ReactiveFormsModule, RouterLink],
  template: `
    <div class="d-flex flex-wrap gap-2 align-items-center mb-3">
      <h1 class="h3 me-auto mb-0">Titles</h1>
      <input class="form-control w-auto" type="search" placeholder="Search" [formControl]="search" />
      <select class="form-select w-auto" [formControl]="status">
        <option value="">All statuses</option>
        <option value="DRAFT">Draft</option>
        <option value="PUBLISHED">Published</option>
        <option value="ARCHIVED">Archived</option>
      </select>
      <a class="btn btn-primary" routerLink="/admin/titles/new">New title</a>
    </div>
    @if (error()) {
      <div class="alert alert-danger">{{ error() }}</div>
    }
    <table class="table align-middle">
      <thead>
        <tr><th>Name</th><th>Type</th><th>Category</th><th>Status</th><th></th></tr>
      </thead>
      <tbody>
        @for (t of page().content; track t.id) {
          <tr>
            <td><a [routerLink]="['/admin/titles', t.id]">{{ t.name }}</a></td>
            <td>{{ t.type }}</td>
            <td>{{ t.categoryName ?? '—' }}</td>
            <td>
              <span class="badge" [class.text-bg-success]="t.status === 'PUBLISHED'" [class.text-bg-secondary]="t.status !== 'PUBLISHED'">
                {{ t.status }}
              </span>
            </td>
            <td class="text-end">
              @if (auth.isAdmin()) {
                <button class="btn btn-sm btn-outline-danger" (click)="remove(t)">Delete</button>
              }
            </td>
          </tr>
        } @empty {
          <tr><td colspan="5" class="text-secondary">No titles yet.</td></tr>
        }
      </tbody>
    </table>
  `,
})
export class TitleListPage {
  private readonly admin = inject(AdminService);
  protected readonly auth = inject(AuthService);

  readonly search = new FormControl('', { nonNullable: true });
  readonly status = new FormControl<TitleStatus | ''>('', { nonNullable: true });
  readonly error = signal<string | null>(null);
  private readonly reload$ = new BehaviorSubject<void>(undefined);

  readonly page = toSignal(
    combineLatest([
      this.search.valueChanges.pipe(startWith(''), debounceTime(250), distinctUntilChanged()),
      this.status.valueChanges.pipe(startWith('' as const)),
      this.reload$,
    ]).pipe(
      switchMap(([q, status]) =>
        this.admin.titles(status, q).pipe(catchError((err) => {
          this.error.set(describeError(err));
          return of(EMPTY);
        })),
      ),
    ),
    { initialValue: EMPTY },
  );

  remove(t: TitleSummary): void {
    if (!confirm(`Delete "${t.name}"? This cannot be undone.`)) return;
    this.admin.remove(t.id).subscribe({
      next: () => this.reload$.next(),
      error: (err) => this.error.set(describeError(err)),
    });
  }
}

const EMPTY: Page<TitleSummary> = { content: [], page: 0, size: 0, totalElements: 0, totalPages: 0 };
